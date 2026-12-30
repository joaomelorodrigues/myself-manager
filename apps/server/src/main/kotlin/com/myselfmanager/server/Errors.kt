package com.myselfmanager.server

import com.myselfmanager.app.sharelink.NO_ENTRY
import io.ktor.http.HttpStatusCode

/** A refusal the app is told about: its status, a stable [code] and a line for a person. */
class ApiException(val status: HttpStatusCode, val code: String, message: String) : RuntimeException(message)

fun badRequest(message: String): Nothing = throw ApiException(HttpStatusCode.BadRequest, "bad_request", message)

fun forbidden(message: String): Nothing = throw ApiException(HttpStatusCode.Forbidden, "forbidden", message)

fun notFound(message: String): Nothing = throw ApiException(HttpStatusCode.NotFound, "not_found", message)

/** An entry the space never had (the space itself is there): `no_entry`, so the app doesn't take it for a space that's gone. */
fun noEntry(): Nothing = throw ApiException(HttpStatusCode.NotFound, NO_ENTRY, "No such entry.")

fun conflict(code: String, message: String): Nothing = throw ApiException(HttpStatusCode.Conflict, code, message)

fun gone(message: String): Nothing = throw ApiException(HttpStatusCode.Gone, "gone", message)

fun tooLarge(message: String): Nothing = throw ApiException(HttpStatusCode.PayloadTooLarge, "too_large", message)
