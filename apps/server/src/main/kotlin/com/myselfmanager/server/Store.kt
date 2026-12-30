package com.myselfmanager.server

import com.myselfmanager.app.sharelink.Applied
import com.myselfmanager.app.sharelink.Entry
import com.myselfmanager.app.sharelink.EntryChange
import com.myselfmanager.app.sharelink.Invite
import com.myselfmanager.app.sharelink.InvitePreview
import com.myselfmanager.app.sharelink.KIND_PERSONAL
import com.myselfmanager.app.sharelink.MAX_BATCH
import com.myselfmanager.app.sharelink.Me
import com.myselfmanager.app.sharelink.Member
import com.myselfmanager.app.sharelink.NewSpace
import com.myselfmanager.app.sharelink.PendingInvite
import com.myselfmanager.app.sharelink.Person
import com.myselfmanager.app.sharelink.PullResult
import com.myselfmanager.app.sharelink.PushResult
import com.myselfmanager.app.sharelink.Role
import com.myselfmanager.app.sharelink.Space
import com.myselfmanager.app.sharelink.joinAppLink
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.security.MessageDigest
import java.security.SecureRandom
import java.sql.ResultSet
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/**
 * Everything the server keeps, and the rules about it: who is in which space with which role,
 * the invites, and the entries' feed. Every method takes the person asking ([userId]) and refuses
 * what their role does not allow; a space they are not in is "not found", whether it exists or not.
 */
class Store(private val db: Db, private val clock: () -> Instant = Instant::now) {

    /** The database answers. */
    fun ping() {
        db.tx { one("select 1 as one") { it.getInt("one") } }
    }

    // ------------------------------------------------------------------ People

    /** The person behind a token, as the identity provider names them now. */
    fun upsertUser(id: String, username: String, name: String) {
        db.tx {
            update(
                """insert into users (id, username, name) values (?, ?, ?)
                   on conflict (id) do update set username = excluded.username, name = excluded.name, seen_at = now()""",
                id, username, name,
            )
        }
    }

    fun me(userId: String): Me = db.tx {
        one("select id, username, name from users where id = ?", userId) { Me(it.getString("id"), it.getString("username"), it.getString("name")) }
            ?: notFound("Sign in again.")
    }

    /** Whoever deleted their account since the server started: their last token may still be in date. */
    private val deleted: MutableSet<String> = ConcurrentHashMap.newKeySet()

    fun isDeleted(userId: String): Boolean = userId in deleted

    /**
     * Deletes the person and every space only they were in. What they shared stays for the others:
     * a space they were the last owner of goes to an editor, or else a viewer, whoever joined first,
     * and what they wrote there no longer says who. Returns the spaces that went, and who to tell.
     */
    fun deleteUser(userId: String): DeletedUser {
        // Before the transaction, so that no request makes them again while it runs.
        deleted += userId
        return runCatching {
            db.tx {
                val spaces = query(
                    """select s.id, s.module, s.kind, s.title, s.seq, s.created_by, s.created_at from spaces s
                       join members m on m.space_id = s.id where m.user_id = ? order by s.id for update of s""",
                    userId,
                ) { it.toRow() }
                val (gone, shared) = spaces.partition { memberIds(it.id) == listOf(userId) }
                gone.forEach { update("delete from spaces where id = ?", it.id) }
                val told = shared.flatMap { memberIds(it.id) }.toSet() - userId
                update("delete from members where user_id = ?", userId)
                shared.filter { owners(it.id) == 0 }.forEach { space ->
                    update(
                        """update members set role = 'owner' where space_id = ? and user_id =
                           (select user_id from members where space_id = ? order by role = 'editor' desc, joined_at, user_id limit 1)""",
                        space.id, space.id,
                    )
                }
                update("insert into users (id, username, name) values ('$NO_ONE', '$NO_ONE', 'Someone who left') on conflict do nothing")
                update("delete from invites where created_by = ? and used_at is null", userId)
                listOf("spaces" to "created_by", "invites" to "created_by", "invites" to "used_by", "entries" to "updated_by", "media" to "created_by")
                    .forEach { (table, column) -> update("update $table set $column = '$NO_ONE' where $column = ?", userId) }
                update("delete from users where id = ?", userId)
                DeletedUser(gone.map { DeletedSpace(it.module, it.id, listOf(userId)) }, told)
            }
        }.onFailure { deleted -= userId }.getOrThrow()
    }

    data class DeletedUser(val spaces: List<DeletedSpace>, val told: Set<String>)

    /** Everyone the person shares a space with: who the owner may add without an invite. */
    fun people(userId: String): List<Person> = db.tx {
        query(
            """select distinct u.id, u.username, u.name
               from members mine
               join members other on other.space_id = mine.space_id and other.user_id <> mine.user_id
               join users u on u.id = other.user_id
               where mine.user_id = ?
               order by u.name""",
            userId,
        ) { Person(it.getString("id"), it.getString("username"), it.getString("name")) }
    }

    // ------------------------------------------------------------------ Spaces

    fun spaces(userId: String, module: String?): List<Space> = db.tx {
        query(
            """$SPACE_SELECT
               where (?::text is null or s.module = ?)
               order by s.created_at, s.id""",
            userId, module, module,
        ) { it.toSpace() }
    }

    fun space(userId: String, spaceId: String): Space = db.tx { spaceFor(userId, spaceId) }

    /**
     * A new space, with the person as its owner. A personal space is made once per person and
     * module: asking again returns the one there is. It needs no title (the app sends none).
     */
    fun createSpace(userId: String, new: NewSpace): Space = db.tx {
        val module = checkName(new.module, "module")
        val kind = checkName(new.kind, "kind")
        val title = if (kind == KIND_PERSONAL) checkTitle(new.title.ifBlank { PERSONAL_TITLE }) else checkTitle(new.title)
        val id = newId()
        val made = update(
            "insert into spaces (id, module, kind, title, created_by) values (?, ?, ?, ?, ?) on conflict do nothing",
            id, module, kind, title, userId,
        )
        if (made == 1) {
            update("insert into members (space_id, user_id, role) values (?, ?, 'owner')", id, userId)
            spaceFor(userId, id)
        } else {
            val existing = one(
                "select id from spaces where created_by = ? and module = ? and kind = ?",
                userId, module, KIND_PERSONAL,
            ) { it.getString("id") } ?: error("A space was not made and none is there")
            spaceFor(userId, existing)
        }
    }

    fun renameSpace(userId: String, spaceId: String, title: String): Pair<Space, List<String>> = db.tx {
        val space = owned(userId, spaceId, "Only an owner can rename it.")
        update("update spaces set title = ? where id = ?", checkTitle(title), space.id)
        spaceFor(userId, space.id) to memberIds(space.id)
    }

    /** Deletes a shared space and everything in it but its files ("Stop sharing"): who was in it, to tell them. */
    fun deleteSpace(userId: String, spaceId: String): DeletedSpace = db.tx {
        val space = owned(userId, spaceId, "Only an owner can stop sharing it.")
        if (space.kind == KIND_PERSONAL) conflict("personal", "Your own space can't be deleted.")
        val members = memberIds(space.id)
        update("delete from spaces where id = ?", space.id)
        DeletedSpace(space.module, space.id, members)
    }

    data class DeletedSpace(val module: String, val id: String, val members: List<String>)

    // ------------------------------------------------------------------ Members

    fun members(userId: String, spaceId: String): List<Member> = db.tx { memberList(access(userId, spaceId).first.id, userId) }

    /** A member's new role: everyone in it now, to tell and to show. A space always keeps an owner. */
    fun setRole(userId: String, spaceId: String, targetId: String, role: Role): List<Member> = db.tx {
        val space = owned(userId, spaceId, "Only an owner can change roles.")
        val current = roleOf(space.id, targetId) ?: notFound("They aren't in it.")
        if (current == Role.OWNER && role != Role.OWNER && owners(space.id) == 1) {
            conflict("last_owner", "Make someone else an owner first.")
        }
        update("update members set role = ? where space_id = ? and user_id = ?", role.key, space.id, targetId)
        memberList(space.id, userId)
    }

    /**
     * Takes [targetId] out of the space: an owner removing someone, or anyone leaving
     * ([targetId] is the person asking). Who to tell, the one who left included.
     */
    fun removeMember(userId: String, spaceId: String, targetId: String): List<String> = db.tx {
        lockSpace(spaceId)
        val (space, mine) = access(userId, spaceId)
        if (space.kind == KIND_PERSONAL) conflict("personal", "Your own space can't be left.")
        if (targetId != userId && !mine.canManage) forbidden("Only an owner can remove people.")
        val current = roleOf(space.id, targetId) ?: notFound("They aren't in it.")
        if (current == Role.OWNER && owners(space.id) == 1) {
            conflict("last_owner", "Make someone else an owner first, or stop sharing.")
        }
        val told = memberIds(space.id)
        update("delete from members where space_id = ? and user_id = ?", space.id, targetId)
        told
    }

    /** Adds someone the owner already shares a space with, without an invite: everyone in it now. */
    fun addMember(userId: String, spaceId: String, targetId: String, role: Role): List<Member> = db.tx {
        val space = owned(userId, spaceId, "Only an owner can add people.")
        if (space.kind == KIND_PERSONAL) conflict("personal", "Your own space can't be shared.")
        if (role == Role.OWNER) badRequest("Add them as an editor or a viewer, then make them an owner.")
        one(
            """select 1 from members mine join members other on other.space_id = mine.space_id
               where mine.user_id = ? and other.user_id = ? limit 1""",
            userId, targetId,
        ) { true } ?: notFound("You don't share anything with them yet: send an invite.")
        if (roleOf(space.id, targetId) != null) conflict("member", "They are in it already.")
        update("insert into members (space_id, user_id, role) values (?, ?, ?)", space.id, targetId, role.key)
        memberList(space.id, userId)
    }

    // ------------------------------------------------------------------ Invites

    fun createInvite(userId: String, spaceId: String, role: Role, publicUrl: String, lasts: Duration = INVITE_LASTS): Invite = db.tx {
        val space = owned(userId, spaceId, "Only an owner can invite people.")
        if (space.kind == KIND_PERSONAL) conflict("personal", "Your own space can't be shared.")
        if (role == Role.OWNER) badRequest("Invite them as an editor or a viewer, then make them an owner.")
        val id = newId()
        val code = newCode()
        val expires = clock().plus(lasts)
        update(
            "insert into invites (id, code_hash, space_id, role, created_by, expires_at) values (?, ?, ?, ?, ?, ?)",
            id, sha256(code), space.id, role.key, userId, expires,
        )
        Invite(id, code, role, "$publicUrl/join/$code", joinAppLink(publicUrl, code), expires.toString())
    }

    fun invites(userId: String, spaceId: String): List<PendingInvite> = db.tx {
        val space = owned(userId, spaceId, "Only an owner can see the invites.")
        query(
            """select i.id, i.role, u.name, i.created_at, i.expires_at from invites i join users u on u.id = i.created_by
               where i.space_id = ? and i.used_at is null and i.revoked_at is null and i.expires_at > ?
               order by i.created_at""",
            space.id, clock(),
        ) { PendingInvite(it.getString("id"), role(it.getString("role")), it.getString("name"), it.instant("created_at").toString(), it.instant("expires_at").toString()) }
    }

    fun revokeInvite(userId: String, spaceId: String, inviteId: String) {
        db.tx {
            val space = owned(userId, spaceId, "Only an owner can withdraw an invite.")
            val done = update(
                "update invites set revoked_at = ? where id = ? and space_id = ? and used_at is null and revoked_at is null",
                clock(), inviteId, space.id,
            )
            if (done == 0) notFound("No such invite.")
        }
    }

    fun previewInvite(userId: String, code: String): InvitePreview = db.tx {
        val invite = inviteByCode(code, lock = false)
        val member = roleOf(invite.spaceId, userId) != null
        if (!member) invite.checkUsable(clock())
        InvitePreview(invite.spaceId, invite.module, invite.kind, invite.title, invite.role, invite.invitedBy, invite.expiresAt.toString(), member)
    }

    /** Joins the invite's space: the space, and who to tell. Someone in it already stays as they were. */
    fun acceptInvite(userId: String, code: String): Pair<Space, List<String>> = db.tx {
        lockSpace(inviteByCode(code, lock = false).spaceId)
        val invite = inviteByCode(code, lock = true)
        if (roleOf(invite.spaceId, userId) != null) return@tx spaceFor(userId, invite.spaceId) to emptyList()
        invite.checkUsable(clock())
        update("insert into members (space_id, user_id, role) values (?, ?, ?)", invite.spaceId, userId, invite.role.key)
        update("update invites set used_by = ?, used_at = ? where id = ?", userId, clock(), invite.id)
        spaceFor(userId, invite.spaceId) to memberIds(invite.spaceId)
    }

    private data class InviteRow(
        val id: String,
        val spaceId: String,
        val module: String,
        val kind: String,
        val title: String,
        val role: Role,
        val invitedBy: String,
        val expiresAt: Instant,
        val used: Boolean,
        val revoked: Boolean,
    ) {
        fun checkUsable(now: Instant) {
            when {
                revoked -> gone("This invite was withdrawn.")
                used -> gone("This invite was used already.")
                expiresAt <= now -> gone("This invite has expired: ask for a new one.")
            }
        }
    }

    private fun Tx.inviteByCode(code: String, lock: Boolean): InviteRow = one(
        """select i.id, i.space_id, s.module, s.kind, s.title, i.role, u.name, i.expires_at, i.used_at, i.revoked_at
           from invites i join spaces s on s.id = i.space_id join users u on u.id = i.created_by
           where i.code_hash = ?${if (lock) " for update of i" else ""}""",
        sha256(code.trim()),
    ) {
        InviteRow(
            it.getString("id"), it.getString("space_id"), it.getString("module"), it.getString("kind"), it.getString("title"),
            role(it.getString("role")), it.getString("name"), it.instant("expires_at"),
            used = it.instantOrNull("used_at") != null, revoked = it.instantOrNull("revoked_at") != null,
        )
    } ?: notFound("This invite doesn't exist.")

    // ------------------------------------------------------------------ Entries

    /**
     * The entries changed after [since], oldest first; only those of [collections] when given. A
     * page stops at [limit] entries or about [budget] bytes of data; [PullResult.more] says to ask
     * again from its seq.
     */
    fun pull(
        userId: String,
        spaceId: String,
        since: Long,
        limit: Int = MAX_BATCH,
        budget: Int = PULL_BUDGET,
        collections: Set<String>? = null,
    ): PullResult = db.tx {
        // The seq and the entries from one snapshot: an entry written in between would be in neither.
        update("set transaction isolation level repeatable read")
        val (space, _) = access(userId, spaceId)
        val most = limit.coerceIn(1, MAX_BATCH)
        val top = space.seq
        // Ahead of the server (it was restored from a backup): everything again.
        val from = if (since > top) 0L else since
        val rows = query(
            """$ENTRY_SELECT
               where space_id = ? and seq > ? and seq <= ? and (?::text[] is null or collection = any(?::text[]))
               order by seq limit ?""",
            space.id, from, top, collections, collections, most + 1,
        ) { rs -> rs.toEntry() to (rs.getString("data")?.length ?: 0) }
        val entries = ArrayList<Entry>()
        var size = 0
        var more = false
        for ((entry, length) in rows) {
            if (entries.size >= most || (entries.isNotEmpty() && size + length > budget)) {
                more = true
                break
            }
            entries += entry
            size += length
        }
        PullResult(seq = if (more) entries.last().seq else top, entries = entries, more = more)
    }

    /** One entry of the space as it is now (a deleted one says so); null when it never was. */
    fun entry(userId: String, spaceId: String, collection: String, id: String): Entry? = db.tx {
        val (space, _) = access(userId, spaceId)
        one("$ENTRY_SELECT where space_id = ? and collection = ? and entry_id = ?", space.id, collection, id) { it.toEntry() }
    }

    /**
     * The live entries of the person's spaces (of [module], or all) with [text] in their JSON, in
     * any case, newest change first: at most [limit], each with its space.
     */
    fun search(userId: String, text: String, module: String?, limit: Int = SEARCH_LIMIT): List<Pair<Space, Entry>> = db.tx {
        val pattern = "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        val found = query(
            """select e.space_id, e.collection, e.entry_id, e.data::text as data, e.deleted, e.seq, e.updated_by, e.updated_at
               from entries e
               join members m on m.space_id = e.space_id and m.user_id = ?
               join spaces s on s.id = e.space_id
               where not e.deleted and (?::text is null or s.module = ?) and e.data::text ilike ?
               order by e.updated_at desc, e.seq desc
               limit ?""",
            userId, module, module, pattern, limit.coerceIn(1, MAX_BATCH),
        ) { rs -> rs.getString("space_id") to rs.toEntry() }
        // Their spaces in one go.
        val ids = found.map { it.first }.distinct()
        val spaces = query("$SPACE_SELECT where s.id = any(?::text[])", userId, ids) { it.toSpace() }.associateBy { it.id }
        // One deleted, or left, since the first question has nothing to show.
        found.mapNotNull { (spaceId, entry) -> spaces[spaceId]?.let { it to entry } }
    }

    /** Writes [changes] in order, each one later than the last: where they landed, and who to tell. */
    fun push(userId: String, spaceId: String, changes: List<EntryChange>): Pair<PushResult, List<String>> = db.tx {
        write(userId, editable(userId, spaceId), changes)
    }

    /** Changes one entry from what it holds now (null for none), with no other write in between. */
    fun edit(userId: String, spaceId: String, collection: String, id: String, change: (JsonElement?) -> JsonElement): Pair<PushResult, List<String>> = db.tx {
        val space = editable(userId, spaceId)
        val now = one("$ENTRY_SELECT where space_id = ? and collection = ? and entry_id = ?", space.id, collection, id) { it.toEntry() }?.data
        write(userId, space, listOf(EntryChange(collection, id, change(now))))
    }

    private fun Tx.write(userId: String, space: SpaceRow, changes: List<EntryChange>): Pair<PushResult, List<String>> {
        if (changes.size > MAX_BATCH) badRequest("At most $MAX_BATCH changes at a time.")
        val texts = changes.map { change ->
            checkName(change.collection, "collection")
            if (change.id.isBlank() || change.id.length > MAX_ID) badRequest("An entry's id must have 1 to $MAX_ID characters.")
            if (!change.deleted && change.data == null) badRequest("${change.collection}/${change.id} has no data.")
            change.data?.takeUnless { change.deleted }?.toString()?.also {
                if (it.length > MAX_ENTRY) tooLarge("${change.collection}/${change.id} is too large.")
            }
        }
        if (changes.isEmpty()) return PushResult(space.seq, emptyList()) to emptyList()
        val top = one("update spaces set seq = seq + ? where id = ? returning seq", changes.size, space.id) { it.getLong("seq") }
            ?: notFound("No such space.")
        val first = top - changes.size + 1
        val now = clock()
        batch(
            """insert into entries (space_id, collection, entry_id, data, deleted, seq, updated_by, updated_at)
               values (?, ?, ?, ?::jsonb, ?, ?, ?, ?)
               on conflict (space_id, collection, entry_id) do update set
                 data = excluded.data, deleted = excluded.deleted, seq = excluded.seq,
                 updated_by = excluded.updated_by, updated_at = excluded.updated_at""",
            changes.mapIndexed { index, change -> listOf(space.id, change.collection, change.id, texts[index], change.deleted, first + index, userId, now) },
        )
        val applied = changes.mapIndexed { index, change -> Applied(change.collection, change.id, first + index) }
        return PushResult(top, applied) to memberIds(space.id)
    }

    // ------------------------------------------------------------------ Media

    /** The space a file may go into: the person must be able to edit it. */
    fun spaceToEdit(userId: String, spaceId: String): SpaceRow = db.tx { editable(userId, spaceId) }

    fun recordMedia(userId: String, spaceId: String, contentType: String, size: Long, sha256: String): MediaRow = db.tx {
        editable(userId, spaceId)
        update(
            """insert into media (id, space_id, content_type, size, sha256, created_by) values (?, ?, ?, ?, ?, ?)
               on conflict (space_id, sha256) do nothing""",
            newId(), spaceId, contentType, size, sha256, userId,
        )
        one(
            """select m.id, m.space_id, s.module, m.content_type, m.size, m.sha256 from media m join spaces s on s.id = m.space_id
               where m.space_id = ? and m.sha256 = ?""",
            spaceId, sha256,
        ) { it.toMedia() } ?: error("The file was not recorded")
    }

    /** Every file the database knows, where it is kept: what a restore puts back. */
    fun allMedia(): List<MediaKey> = db.tx {
        query("select distinct s.module, m.space_id, m.sha256 from media m join spaces s on s.id = m.space_id") {
            MediaKey(it.getString("module"), it.getString("space_id"), it.getString("sha256"))
        }
    }

    fun media(userId: String, mediaId: String): MediaRow = db.tx {
        one(
            """select m.id, m.space_id, s.module, m.content_type, m.size, m.sha256 from media m
               join spaces s on s.id = m.space_id
               join members mm on mm.space_id = m.space_id and mm.user_id = ?
               where m.id = ?""",
            userId, mediaId,
        ) { it.toMedia() } ?: notFound("No such file.")
    }

    data class MediaRow(val id: String, val spaceId: String, val module: String, val contentType: String, val size: Long, val sha256: String)

    private fun ResultSet.toMedia() = MediaRow(
        getString("id"), getString("space_id"), getString("module"), getString("content_type"), getLong("size"), getString("sha256"),
    )

    // ------------------------------------------------------------------ Export

    /** Every space, its people and its live entries, for the daily copy: one space at a time. */
    fun forEachSpace(block: (ExportedSpace) -> Unit) {
        val ids = db.tx { query("select id from spaces order by module, created_at") { it.getString("id") } }
        ids.forEach { id ->
            val exported = db.tx {
                val space = one("select id, module, kind, title, seq, created_by, created_at from spaces where id = ?", id) { it.toRow() }
                    ?: return@tx null
                val members = memberList(id)
                val entries = query(
                    "select collection, entry_id, data::text as data from entries where space_id = ? and not deleted order by collection, entry_id",
                    id,
                ) { Triple(it.getString("collection"), it.getString("entry_id"), json.parseToJsonElement(it.getString("data"))) }
                ExportedSpace(space, members, entries)
            }
            exported?.let(block)
        }
    }

    data class ExportedSpace(val space: SpaceRow, val members: List<Member>, val entries: List<Triple<String, String, JsonElement>>)

    // ------------------------------------------------------------------ Helpers

    data class SpaceRow(val id: String, val module: String, val kind: String, val title: String, val seq: Long, val createdBy: String, val createdAt: Instant)

    private fun ResultSet.toRow() = SpaceRow(
        getString("id"), getString("module"), getString("kind"), getString("title"), getLong("seq"), getString("created_by"), instant("created_at"),
    )

    /** The space and the person's role in it; "not found" when they are not in it. */
    private fun Tx.access(userId: String, spaceId: String): Pair<SpaceRow, Role> = one(
        """select s.id, s.module, s.kind, s.title, s.seq, s.created_by, s.created_at, m.role
           from spaces s join members m on m.space_id = s.id and m.user_id = ? where s.id = ?""",
        userId, spaceId,
    ) { it.toRow() to role(it.getString("role")) } ?: notFound("No such space.")

    /**
     * Holds the space until the transaction ends. Whatever a role decides takes it before reading
     * the roles, so none goes by a role another is changing. Always before the space's invites and
     * members, so that two never wait for each other.
     */
    private fun Tx.lockSpace(spaceId: String) {
        one("select id from spaces where id = ? for update", spaceId) { it.getString("id") }
    }

    /** The space, when the person may change what is in it. */
    private fun Tx.editable(userId: String, spaceId: String): SpaceRow {
        lockSpace(spaceId)
        val (space, role) = access(userId, spaceId)
        if (!role.canEdit) forbidden("You can only view this.")
        return space
    }

    /** The space, when the person is one of its owners; [refusal] for anyone else in it. */
    private fun Tx.owned(userId: String, spaceId: String, refusal: String): SpaceRow {
        lockSpace(spaceId)
        val (space, role) = access(userId, spaceId)
        if (!role.canManage) forbidden(refusal)
        return space
    }

    private fun Tx.spaceFor(userId: String, spaceId: String): Space =
        one("$SPACE_SELECT where s.id = ?", userId, spaceId) { it.toSpace() } ?: notFound("No such space.")

    private fun ResultSet.toEntry() = Entry(
        collection = getString("collection"),
        id = getString("entry_id"),
        data = getString("data")?.let(json::parseToJsonElement),
        deleted = getBoolean("deleted"),
        seq = getLong("seq"),
        by = getString("updated_by"),
        at = instant("updated_at").toString(),
    )

    private fun ResultSet.toSpace() = Space(
        id = getString("id"),
        module = getString("module"),
        kind = getString("kind"),
        title = getString("title"),
        role = role(getString("role")),
        seq = getLong("seq"),
        members = getInt("members"),
        createdAt = instant("created_at").toString(),
    )

    private fun Tx.roleOf(spaceId: String, userId: String): Role? =
        one("select role from members where space_id = ? and user_id = ?", spaceId, userId) { role(it.getString("role")) }

    private fun Tx.owners(spaceId: String): Int =
        one("select count(*) as n from members where space_id = ? and role = 'owner'", spaceId) { it.getInt("n") } ?: 0

    /** The people in the space, in the order they joined; [userId] is "you". */
    private fun Tx.memberList(spaceId: String, userId: String? = null): List<Member> = query(
        """select u.id, u.username, u.name, m.role from members m join users u on u.id = m.user_id
           where m.space_id = ? order by m.joined_at, u.name""",
        spaceId,
    ) { Member(it.getString("id"), it.getString("username"), it.getString("name"), role(it.getString("role")), you = it.getString("id") == userId) }

    private fun Tx.memberIds(spaceId: String): List<String> =
        query("select user_id from members where space_id = ?", spaceId) { it.getString("user_id") }

    companion object {
        val INVITE_LASTS: Duration = Duration.ofDays(7)

        /** About how much data one pull returns before it says there is more. */
        const val PULL_BUDGET = 8 * 1024 * 1024

        /** The largest entry, as JSON text. */
        const val MAX_ENTRY = 4 * 1024 * 1024

        const val MAX_ID = 200

        /** Stands for whoever deleted their account, where something they shared says who. */
        private const val NO_ONE = "deleted"

        /** The most entries a search returns. */
        const val SEARCH_LIMIT = 40

        /** A personal space's title, when it was given none. */
        const val PERSONAL_TITLE = "Personal"

        private const val SPACE_SELECT = """select s.id, s.module, s.kind, s.title, s.seq, s.created_at, m.role,
               (select count(*) from members x where x.space_id = s.id) as members
               from spaces s join members m on m.space_id = s.id and m.user_id = ?"""

        private const val ENTRY_SELECT = "select collection, entry_id, data::text as data, deleted, seq, updated_by, updated_at from entries"

        private val json = Json

        private val NAME = Regex("[a-z][a-z0-9_-]{0,39}")

        private fun checkName(value: String, what: String): String =
            value.takeIf { NAME.matches(it) } ?: badRequest("The $what must be lowercase letters, digits, '-' or '_'.")

        private fun checkTitle(value: String): String =
            value.trim().takeIf { it.isNotEmpty() && it.length <= 200 } ?: badRequest("A title must have 1 to 200 characters.")

        private fun role(key: String): Role = Role.entries.first { it.key == key }

        private val random = SecureRandom()

        fun newId(): String = token(16)

        /** An invite's code: 192 random bits. */
        fun newCode(): String = token(24)

        private fun token(bytes: Int): String =
            Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(bytes).also(random::nextBytes))

        fun sha256(text: String): String = sha256(text.toByteArray())

        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}

/** The role's name in the database: "owner", "editor", "viewer". */
val Role.key: String get() = name.lowercase()
