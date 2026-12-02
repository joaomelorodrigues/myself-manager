package com.myself.app.mind

import com.myself.app.export.LisbonTime
import com.myself.app.migration.MIND_NAS_RENAME
import com.myself.app.modules.ModuleNas
import com.myself.app.modules.withModuleNas
import com.myself.app.nas.NamedBytes
import com.myself.app.platform.PlatformContext

/** Mind's folder on the NAS, below the base folder: one `mind_<day>.json` per day. */
const val MIND_FOLDER = "Mind"

/** Mind on the NAS: the day's exercises go up as they are done. Nothing for a sync to do. */
object MindNas : ModuleNas {
    override val renames = listOf(MIND_NAS_RENAME)
}

/** Sends today's exercises in [data] as `mind_<day>.json`. Nothing while Mind is off. */
suspend fun uploadMindDay(context: PlatformContext, data: MindFile) {
    val day = LisbonTime.today()
    val body = mindDayPayload(data, day)
    withModuleNas(context, MindModule, MIND_FOLDER) { session ->
        session.upload(NamedBytes("mind_$day.json", body.encodeToByteArray()))
    }
}
