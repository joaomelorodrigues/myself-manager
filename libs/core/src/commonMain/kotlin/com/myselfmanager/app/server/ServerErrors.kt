package com.myselfmanager.app.server

/**
 * What went wrong with the Myself Manager Server, in plain words ([message]) for the module that met it:
 * the connection's ([ServerUnreachable], [SignInNeeded]) are the same for every module on that
 * server; what the server refused ([ServerRefused]) is the module's own.
 */
sealed class ServerException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** The server (or its sign-in) did not answer: offline, or down. What changed waits on the phone. */
class ServerUnreachable(message: String = OUT_OF_REACH, cause: Throwable? = null) : ServerException(message, cause)

/** No one is signed in on this server, or the sign-in ran out: the person signs in again. */
class SignInNeeded(message: String = "Sign in to the server again.") : ServerException(message)

/** The browser sign-in was closed before it finished. */
class SignInCancelled : ServerException("The sign-in was closed.")

/**
 * The server said no: [status] and its [code] (`forbidden`, `not_found`, `last_owner`…), with its
 * own line as the message.
 */
class ServerRefused(val status: Int, val code: String, message: String) : ServerException(message) {
    /**
     * Asked of a space: it is no longer there for this person (deleted, or they were removed from
     * it). The server answers a space someone isn't in as one that doesn't exist.
     */
    val spaceGone: Boolean get() = status == 404 && code != com.myselfmanager.app.sharelink.NO_ENTRY

    /** Their role doesn't let them (a Viewer who tried to change something). */
    val notAllowed: Boolean get() = status == 403
}

/** What a module shows while its server is out of reach: nothing is lost, it waits. */
const val OUT_OF_REACH = "The server can't be reached. What changed waits on the phone."
