package com.myselfmanager.app.modules

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Data changed under the modules' pages (a sync brought it from the server): the module's id, for its page to read it again. */
object ModuleData {
    private val flow = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val changes: SharedFlow<String> = flow.asSharedFlow()

    fun changed(moduleId: String) {
        flow.tryEmit(moduleId)
    }
}
