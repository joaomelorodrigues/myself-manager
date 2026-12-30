package com.myselfmanager.app.meals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.meals.resources.Res as MealsRes
import com.myselfmanager.app.meals.resources.ic_cart
import com.myselfmanager.app.meals.resources.ic_pantry
import com.myselfmanager.app.platform.isoDateOrNull
import com.myselfmanager.app.platform.plusDays
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_add
import com.myselfmanager.app.resources.ic_delete
import com.myselfmanager.app.resources.ic_more
import com.myselfmanager.app.ui.shortDate
import com.myselfmanager.app.ui.theme.AppMenu
import com.myselfmanager.app.ui.theme.AppMenuDivider
import com.myselfmanager.app.ui.theme.AppMenuItem
import com.myselfmanager.app.ui.theme.CheckCircle
import com.myselfmanager.app.ui.theme.DateField
import com.myselfmanager.app.ui.theme.DeleteDialog
import com.myselfmanager.app.ui.theme.DismissDialog
import com.myselfmanager.app.ui.theme.EmptyState
import com.myselfmanager.app.ui.theme.GroupHeader
import com.myselfmanager.app.ui.theme.GroupSlice
import com.myselfmanager.app.ui.theme.HeartStart
import com.myselfmanager.app.ui.theme.PickChip
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
import com.myselfmanager.app.ui.theme.TextTertiary
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource

// ---------------------------------------------------------------- Groceries

/**
 * What to buy, by aisle in the order a shop is walked. A tick puts it in the basket, at the
 * bottom; what is bought can go into the pantry. A tap on a line changes it.
 */
@Composable
internal fun GroceriesSection(state: MealsUi, on: MealsActions) {
    var editing by remember { mutableStateOf<GroceryItem?>(null) }
    var clearing by remember { mutableStateOf(false) }
    val items = state.file.groceries
    val open = items.filter { !it.done }
    val bought = items.filter { it.done }
    val folded = remember { mutableStateMapOf<String, Boolean>() }
    Column(Modifier.fillMaxSize()) {
        AddRow("Add: “2 lemons”, “milk”", on::addGrocery, Modifier.testTag("add-grocery")) {
            var menu by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp), enabled = items.isNotEmpty()) {
                    Icon(painterResource(Res.drawable.ic_more), contentDescription = "Grocery options", tint = if (items.isNotEmpty()) TextPrimary else TextTertiary)
                }
                AppMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    AppMenuItem(
                        "Bought into the pantry",
                        icon = MealsRes.drawable.ic_pantry,
                        detail = "What's ticked goes on the pantry's list",
                        enabled = bought.isNotEmpty(),
                        onClick = {
                            menu = false
                            on.boughtToPantry()
                        },
                    )
                    AppMenuItem("Clear what's ticked", icon = Res.drawable.ic_delete, enabled = bought.isNotEmpty(), onClick = {
                        menu = false
                        on.clearBought()
                    })
                    AppMenuDivider()
                    AppMenuItem("Clear the list", icon = Res.drawable.ic_delete, destructive = true, onClick = {
                        menu = false
                        clearing = true
                    })
                }
            }
        }
        if (items.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                EmptyState(
                    "Nothing to buy",
                    "Add a recipe's ingredients from its page, or the whole week's from the plan. What's in the pantry is left out.",
                    icon = MealsRes.drawable.ic_cart,
                )
            }
            return@Column
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("groceries"), contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp)) {
            Aisle.entries.forEach { aisle ->
                val rows = open.filter { Aisle.of(it.aisle) == aisle }
                if (rows.isNotEmpty()) groceryGroup(aisle.key, aisle.label, rows, folded, on, onEdit = { editing = it })
            }
            if (bought.isNotEmpty()) groceryGroup(BASKET, "In the basket", bought, folded, on, onEdit = { editing = it })
        }
    }
    editing?.let { item ->
        GroceryDialog(item, onDismiss = { editing = null }, on = on)
    }
    if (clearing) {
        DeleteDialog(
            title = "Clear the list?",
            body = "Every grocery goes, ticked or not.",
            onDismiss = { clearing = false },
            onConfirm = {
                clearing = false
                on.clearGroceries()
            },
        )
    }
}

private const val BASKET = "basket"

private fun LazyListScope.groceryGroup(
    key: String,
    title: String,
    rows: List<GroceryItem>,
    folded: MutableMap<String, Boolean>,
    on: MealsActions,
    onEdit: (GroceryItem) -> Unit,
) {
    val open = folded[key] != true
    item(key = "head-$key") {
        GroupHeader(title, rows.size, open, onToggle = { folded[key] = open }, modifier = Modifier.padding(top = 4.dp))
    }
    if (!open) return
    itemsIndexed(rows, key = { _, item -> item.id }) { index, item ->
        GroupSlice(index, rows.size) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(role = Role.Button, onClickLabel = "Change") { onEdit(item) }
                    .padding(end = 16.dp)
                    .testTag("grocery-${item.id}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CheckCircle(done = item.done, label = item.name, onToggle = { on.toggleGrocery(item.id) }, size = 22.dp)
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            item.name,
                            color = if (item.done) TextTertiary else TextPrimary,
                            style = MaterialTheme.typography.bodyLarge,
                            textDecoration = if (item.done) TextDecoration.LineThrough else null,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        val amount = amountText(item.quantity, item.unit)
                        if (amount.isNotEmpty()) {
                            Text("  $amount", color = if (item.done) TextTertiary else MealsTint, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                    }
                    val more = listOfNotNull(item.note.takeIf { it.isNotBlank() }, item.recipes.takeIf { it.isNotEmpty() }?.let { "for " + it.joinToString(", ") })
                    if (more.isNotEmpty()) {
                        Text(more.joinToString(" · "), color = TextTertiary, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** A grocery's name, amount and aisle; and Delete. The aisle chosen is kept for the next time. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroceryDialog(item: GroceryItem, onDismiss: () -> Unit, on: MealsActions) {
    var name by rememberSaveable(item.id) { mutableStateOf(item.name) }
    var amount by rememberSaveable(item.id) { mutableStateOf(amountText(item.quantity, item.unit)) }
    var aisle by rememberSaveable(item.id) { mutableStateOf(item.aisle) }
    DismissDialog(
        onDismiss = onDismiss,
        title = "Change",
        confirm = {
            TextButton(onClick = {
                on.editGrocery(item.id, name, amount, Aisle.of(aisle))
                onDismiss()
            }, enabled = name.isNotBlank()) { Text("Save") }
        },
        dismiss = {
            TextButton(onClick = {
                on.deleteGrocery(item.id)
                onDismiss()
            }) { Text("Delete", color = HeartStart) }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(amount, { amount = it }, label = { Text("Amount") }, placeholder = { Text("2 cups, 400 g") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            AislePicker(Aisle.of(aisle)) { aisle = it.key }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AislePicker(chosen: Aisle, onPick: (Aisle) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Label("Aisle")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Aisle.entries.forEach { aisle -> PickChip(aisle.label, onClick = { onPick(aisle) }, active = aisle == chosen) }
        }
    }
}

/** A field to add a line, its + and, beside them, [trailing] (a menu). */
@Composable
private fun AddRow(hint: String, onAdd: (String) -> Unit, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    var text by rememberSaveable { mutableStateOf("") }
    val add = {
        if (text.isNotBlank()) {
            onAdd(text)
            text = ""
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(painterResource(Res.drawable.ic_add), contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { add() }),
            modifier = modifier.weight(1f),
        )
        trailing()
    }
}

// ---------------------------------------------------------------- Pantry

/**
 * What is at home, by aisle. Its ingredients stay unticked when a recipe goes to Groceries; one
 * running low goes onto the list with its cart. A tap changes it, with the day it goes off.
 */
@Composable
internal fun PantrySection(state: MealsUi, on: MealsActions) {
    var editing by remember { mutableStateOf<PantryItem?>(null) }
    val items = state.file.pantry
    val folded = remember { mutableStateMapOf<String, Boolean>() }
    Column(Modifier.fillMaxSize()) {
        AddRow("Add what you have: “rice”, “olive oil”", on::addPantry, Modifier.testTag("add-pantry"))
        if (items.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                EmptyState(
                    "The pantry is empty",
                    "What you have at home. When a recipe's ingredients go to Groceries, what's here stays unticked.",
                    icon = MealsRes.drawable.ic_pantry,
                )
            }
            return@Column
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("pantry"), contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp)) {
            Aisle.entries.forEach { aisle ->
                val rows = items.filter { Aisle.of(it.aisle) == aisle }.sortedBy { it.name.lowercase() }
                if (rows.isEmpty()) return@forEach
                val open = folded[aisle.key] != true
                item(key = "head-${aisle.key}") {
                    GroupHeader(aisle.label, rows.size, open, onToggle = { folded[aisle.key] = open }, modifier = Modifier.padding(top = 4.dp))
                }
                if (open) {
                    itemsIndexed(rows, key = { _, item -> item.id }) { index, item ->
                        GroupSlice(index, rows.size) { PantryRow(item, state.today, on, onEdit = { editing = item }) }
                    }
                }
            }
        }
    }
    editing?.let { item -> PantryDialog(item, onDismiss = { editing = null }, on = on) }
}

@Composable
private fun PantryRow(item: PantryItem, today: LocalDate, on: MealsActions, onEdit: () -> Unit) {
    val expires = isoDateOrNull(item.expires)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClickLabel = "Change") { onEdit() }
            .padding(start = 16.dp)
            .testTag("pantry-${item.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(item.name, color = TextPrimary, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (expires != null) {
                val soon = expires <= today.plusDays(2)
                Text(
                    if (expires < today) "Went off on ${shortDate(expires)}" else "Goes off ${shortDate(expires)}",
                    color = if (soon) HeartStart else TextTertiary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        IconButton(onClick = { on.pantryToGroceries(item.id) }, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(MealsRes.drawable.ic_cart), contentDescription = "Add ${item.name} to Groceries", tint = MealsTint, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun PantryDialog(item: PantryItem, onDismiss: () -> Unit, on: MealsActions) {
    var name by rememberSaveable(item.id) { mutableStateOf(item.name) }
    var aisle by rememberSaveable(item.id) { mutableStateOf(item.aisle) }
    var expires by rememberSaveable(item.id) { mutableStateOf(item.expires.orEmpty()) }
    DismissDialog(
        onDismiss = onDismiss,
        title = "Change",
        confirm = {
            TextButton(onClick = {
                on.editPantry(item.id, name, Aisle.of(aisle), expires.takeIf { it.isNotBlank() })
                onDismiss()
            }, enabled = name.isNotBlank()) { Text("Save") }
        },
        dismiss = {
            TextButton(onClick = {
                on.deletePantry(item.id)
                onDismiss()
            }) { Text("Delete", color = HeartStart) }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                DateField(expires, { expires = it }, "Goes off", Modifier.weight(1f))
                if (expires.isNotBlank()) TextButton(onClick = { expires = "" }) { Text("Clear") }
            }
            AislePicker(Aisle.of(aisle)) { aisle = it.key }
        }
    }
}
