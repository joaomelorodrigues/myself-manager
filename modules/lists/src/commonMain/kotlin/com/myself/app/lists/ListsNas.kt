package com.myself.app.lists

import com.myself.app.modules.NasJsonFile
import com.myself.app.platform.filesPath

/** Lists' folder on the NAS, below the base folder. */
const val LISTS_FOLDER = "Lists"

/** The file it keeps there: the lists and their items, as on the phone. */
const val LISTS_NAS_FILE = "lists.json"

/**
 * Lists on the NAS: its whole file, kept the same on both sides. A change on the phone goes up;
 * one made on the NAS (by hand, or by an assistant) comes down ([NasJsonFile]).
 */
val ListsNas = NasJsonFile(
    module = { ListsModule },
    folder = LISTS_FOLDER,
    name = LISTS_NAS_FILE,
    serializer = ListsFile.serializer(),
    read = { ListsStore(it.filesPath).read() },
    write = { context, data -> ListsStore(context.filesPath).write(data) },
    changedAt = { ListsStore(it.filesPath).changedAt() },
    isEmpty = { it.lists.isEmpty() && it.items.isEmpty() },
    describe = { file ->
        val lists = file.lists.size.let { if (it == 1) "1 list" else "$it lists" }
        "$lists, ${itemCount(file.items.size)}"
    },
)
