package com.myselfmanager.server

import com.myselfmanager.app.sharelink.ServerEvent
import com.myselfmanager.app.sharelink.TYPE_SPACE
import com.myselfmanager.app.sharelink.TYPE_SPACES
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * What the server tells the apps listening (`GET /events`): a space's entries changed, or a
 * person's spaces did. One server process holds every connection, so this is all in memory.
 */
class EventHub {
    data class Delivery(val to: Set<String>, val event: ServerEvent) {
        /** The event as sent, encoded once for every app listening. */
        val json: String = wire.encodeToString(ServerEvent.serializer(), event)
    }

    private val flow = MutableSharedFlow<Delivery>(extraBufferCapacity = 1024, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val deliveries: SharedFlow<Delivery> = flow.asSharedFlow()

    /** A space's entries changed, up to [seq]: for everyone in it. */
    fun spaceChanged(spaceId: String, seq: Long, to: Collection<String>) {
        if (to.isNotEmpty()) flow.tryEmit(Delivery(to.toSet(), ServerEvent(TYPE_SPACE, spaceId, seq)))
    }

    /** [to]'s spaces changed (joined, left, removed, renamed, a role): they read them again. */
    fun spacesChanged(to: Collection<String>, spaceId: String? = null) {
        if (to.isNotEmpty()) flow.tryEmit(Delivery(to.toSet(), ServerEvent(TYPE_SPACES, spaceId)))
    }
}
