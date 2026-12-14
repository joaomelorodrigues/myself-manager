package com.myself.app.lists

import com.myself.app.modules.NasJsonFile
import com.myself.app.platform.filesPath

/** Lists' folder on the NAS, below the base folder. */
const val LISTS_FOLDER = "Lists"

/** The file it keeps there: the lists and their items, as on the phone. */
const val LISTS_NAS_FILE = "lists.json"

/**
 * Lists' file on the NAS, from before the Myself Server: its last copy there is taken once
 * ([com.myself.app.migration.NasToServer]), then it stays as an archive. What it brings replaces
 * only the person's own lists ([withOwn]).
 */
val ListsNas = NasJsonFile(
    module = { ListsModule },
    folder = LISTS_FOLDER,
    name = LISTS_NAS_FILE,
    serializer = ListsFile.serializer(),
    read = { ListsStore(it.filesPath).read() },
    write = { context, data -> ListsStore(context.filesPath).update { it.withOwn(data) } },
    changedAt = { ListsStore(it.filesPath).changedAt() },
    isEmpty = { it.lists.isEmpty() && it.items.isEmpty() },
    describe = { file ->
        val lists = file.lists.size.let { if (it == 1) "1 list" else "$it lists" }
        "$lists, ${itemCount(file.items.size)}"
    },
)
