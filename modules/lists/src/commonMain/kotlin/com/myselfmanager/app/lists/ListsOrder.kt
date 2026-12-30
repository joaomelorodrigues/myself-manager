package com.myselfmanager.app.lists

import com.myselfmanager.app.server.inPlaceOrder
import com.myselfmanager.app.server.mergeById
import com.myselfmanager.app.server.ranked

/*
 * The order of the items, kept as a place each ([Item.pos]) rather than by where they are in the
 * file, and the page's changes put onto a file that a sync changed meanwhile. Both let two phones
 * (or two people, in a shared list) change the same lists without either losing what the other did.
 */

/**
 * Every item with a place that agrees with the order it is in, list by list: a drag changes the
 * dragged item's only, and one change goes to the server ([ranked]).
 */
fun ListsFile.ranked(): ListsFile {
    val ranked = items.ranked({ it.listId }, { it.pos }) { item, pos -> item.copy(pos = pos) }
    return if (ranked === items) this else copy(items = ranked)
}

/** The items of each list in the order of their places, the same on every phone. */
fun ListsFile.inPlaceOrder(): ListsFile {
    val sorted = items.inPlaceOrder({ it.listId }, { it.pos }, { it.id })
    return if (sorted === items) this else copy(items = sorted)
}

/**
 * What the page changed from [base] to [mine], put onto [this] (the file as a sync may have left
 * it): each list and item changed on the page is the page's, every other is as the file has it.
 */
fun ListsFile.withChanges(base: ListsFile, mine: ListsFile): ListsFile {
    val lists = mergeById(lists, base.lists, mine.lists) { it.id }
    val items = mergeById(items, base.items, mine.items) { it.id }
    if (lists === this.lists && items === this.items) return this
    return ListsFile(lists, items).inPlaceOrder().ranked()
}
