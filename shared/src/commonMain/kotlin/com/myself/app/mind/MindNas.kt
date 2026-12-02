package com.myself.app.mind

import com.myself.app.export.LisbonTime
import com.myself.app.migration.MIND_NAS_RENAME
import com.myself.app.modules.ModuleNas
import com.myself.app.modules.withModuleNas
import com.myself.app.nas.NamedBytes
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.sync.SyncOutcome

/** Mind's folder on the NAS, below the base folder: one `mind_<day>.json` per day. */
const val MIND_FOLDER = "Mind"

/**
 * Mind on the NAS: the day's exercises go up as they are done. Nothing for a sync to do; "Send
 * now" sends today's again (one that did not go up while the NAS was out of reach).
 */
object MindNas : ModuleNas {
    override val folder = MIND_FOLDER
    override val renames = listOf(MIND_NAS_RENAME)

    override suspend fun sendNow(context: PlatformContext): SyncOutcome? {
        val data = MindStore(context.filesPath).read()
        val today = LisbonTime.today().toString()
        if (data.attempts.none { attemptDay(it.at) == today }) return null
        if (!uploadMindDay(context, data)) return null
        return SyncOutcome(success = true, retry = false, message = "Today's exercises sent.")
    }
}

/** Sends today's exercises in [data] as `mind_<day>.json`; false, without sending, while Mind keeps no copy on the NAS. */
suspend fun uploadMindDay(context: PlatformContext, data: MindFile): Boolean {
    val day = LisbonTime.today()
    val body = mindDayPayload(data, day)
    return withModuleNas(context, MindModule, MIND_FOLDER) { session ->
        session.upload(NamedBytes("mind_$day.json", body.encodeToByteArray()))
    } != null
}
