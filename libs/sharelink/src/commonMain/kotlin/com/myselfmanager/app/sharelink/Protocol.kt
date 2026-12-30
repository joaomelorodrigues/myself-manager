package com.myselfmanager.app.sharelink

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/*
 * What the app and the Myself Manager Server say to each other. The server keeps a module's data as
 * entries in spaces and knows nothing of what they mean: each module decides what its spaces and
 * entries are. Times are ISO 8601 in UTC ("2026-12-14T11:42:00Z").
 */

/** What a person may do in a space. The same three in every module; the server enforces them. */
@Serializable
enum class Role {
    /** Everything an editor may, and the people: invite, change roles, remove; rename; stop sharing. */
    @SerialName("owner")
    OWNER,

    /** Sees and changes what is in the space. */
    @SerialName("editor")
    EDITOR,

    /** Only sees it. */
    @SerialName("viewer")
    VIEWER,
    ;

    val canEdit: Boolean get() = this != VIEWER
    val canManage: Boolean get() = this == OWNER

    /** Its name in the app: "Owner", "Editor", "Viewer". */
    val label: String get() = name.lowercase().replaceFirstChar { it.uppercase() }
}

/** How the app signs in to this server: an OpenID Connect provider (Keycloak), by its issuer. */
@Serializable
data class AuthConfig(
    val issuer: String,
    val clientId: String,
    val scopes: List<String>,
)

/** The person signed in. */
@Serializable
data class Me(val id: String, val username: String, val name: String)

/**
 * A space: what one module keeps for the people in it, with their roles. Every person has one
 * [KIND_PERSONAL] space per module; a module that shares makes more (a list, a household).
 */
@Serializable
data class Space(
    val id: String,
    val module: String,
    val kind: String,
    val title: String,
    /** The role of the person asking. */
    val role: Role,
    /** The space's last change: entries changed after it have a higher one. */
    val seq: Long,
    val members: Int,
    val createdAt: String,
)

/** Every person's own space in a module: made on first use, never shared. */
const val KIND_PERSONAL = "personal"

@Serializable
data class NewSpace(val module: String, val kind: String, val title: String)

@Serializable
data class SpaceUpdate(val title: String)

@Serializable
data class Member(
    val userId: String,
    val username: String,
    val name: String,
    val role: Role,
    /** The person asking. */
    val you: Boolean = false,
)

@Serializable
data class RoleChange(val role: Role)

/** Someone the owner already shares something with ([Person]), added without an invite. */
@Serializable
data class AddMember(val userId: String, val role: Role)

/** Someone the person asking shares a space with. */
@Serializable
data class Person(val id: String, val username: String, val name: String)

@Serializable
data class NewInvite(val role: Role)

/**
 * An invite just made. [code] is shown once: the server keeps only its hash. [link] is the page
 * to send (it opens the app); [appLink] opens the app directly.
 */
@Serializable
data class Invite(
    val id: String,
    val code: String,
    val role: Role,
    val link: String,
    val appLink: String,
    val expiresAt: String,
)

/** An invite still waiting, as the owners see it (without its code). */
@Serializable
data class PendingInvite(
    val id: String,
    val role: Role,
    val createdBy: String,
    val createdAt: String,
    val expiresAt: String,
)

/** What an invite leads to, before it is accepted. */
@Serializable
data class InvitePreview(
    val spaceId: String,
    val module: String,
    val kind: String,
    val title: String,
    val role: Role,
    val invitedBy: String,
    val expiresAt: String,
    /** The person asking is in the space already. */
    val member: Boolean,
)

/**
 * One thing a module keeps in a space: its [collection] ("item", "recipe") and its [id] there,
 * with its [data] as the module writes it. A deleted one keeps its place in the feed, without data.
 */
@Serializable
data class Entry(
    val collection: String,
    val id: String,
    val data: JsonElement? = null,
    val deleted: Boolean = false,
    /** The change that wrote it last. */
    val seq: Long = 0,
    /** Who wrote it last. */
    val by: String? = null,
    val at: String? = null,
)

/** A change sent by the app: the entry's new [data], or [deleted]. */
@Serializable
data class EntryChange(
    val collection: String,
    val id: String,
    val data: JsonElement? = null,
    val deleted: Boolean = false,
)

@Serializable
data class PushRequest(val changes: List<EntryChange>)

/** Where each change sent landed in the feed. */
@Serializable
data class PushResult(val seq: Long, val applied: List<Applied>)

@Serializable
data class Applied(val collection: String, val id: String, val seq: Long)

/** The entries changed after the asked seq, oldest first; [more] when there are more to ask for. */
@Serializable
data class PullResult(val seq: Long, val entries: List<Entry>, val more: Boolean = false)

/** A file kept for a space (a photo, a PDF), by its content. */
@Serializable
data class MediaRef(val id: String, val contentType: String, val size: Long, val sha256: String)

/**
 * What the server tells the app while it listens: [TYPE_SPACE] when a space's entries changed
 * (with [spaceId] and [seq]), [TYPE_SPACES] when the person's spaces changed (joined, left,
 * removed, renamed, a role changed).
 */
@Serializable
data class ServerEvent(val type: String, val spaceId: String? = null, val seq: Long? = null)

const val TYPE_SPACE = "space"
const val TYPE_SPACES = "spaces"

/** A refusal: [error] is stable ("forbidden", "not_found", "gone"…), [message] reads to a person. */
@Serializable
data class ApiError(val error: String, val message: String)

/** The most changes one push may carry, and the most entries one pull returns. */
const val MAX_BATCH = 500

/** The error code of an entry a space never had, beside a space that isn't there (`not_found`). */
const val NO_ENTRY = "no_entry"
