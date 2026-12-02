package com.myself.app.listas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.openUri
import com.myself.app.resources.Res
import com.myself.app.resources.ic_add
import com.myself.app.resources.ic_check
import com.myself.app.resources.ic_delete
import com.myself.app.resources.ic_layers
import com.myself.app.resources.ic_more
import com.myself.app.resources.ic_open
import com.myself.app.resources.ic_refresh
import com.myself.app.resources.ic_remove
import com.myself.app.resources.ic_search
import com.myself.app.resources.ic_star
import com.myself.app.resources.ic_star_outline
import com.myself.app.tarefas.DeleteDialog
import com.myself.app.tarefas.PickChip
import com.myself.app.tarefas.projectColor
import com.myself.app.ui.ptShortDate
import com.myself.app.ui.theme.AppMenu
import com.myself.app.ui.theme.AppMenuDivider
import com.myself.app.ui.theme.AppMenuItem
import com.myself.app.ui.theme.ChipShape
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.DismissDialog
import com.myself.app.ui.theme.FoodStart
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.Ink
import com.myself.app.ui.theme.Lime
import com.myself.app.ui.theme.Surface as CardColor
import com.myself.app.ui.theme.SurfaceHigh
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import com.myself.app.ui.theme.TextTertiary
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource

/**
 * One item. A collection's item shows its cover and record, its state, your stars, the episode or
 * page you are on, your notes and the synopsis. A simple item is its line, a tick and a note (and the
 * link's preview, when it is one). There is no "Guardar": every change is kept as it is made.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ItemPage(state: ListasUi, item: Item?, list: Lista?, on: ListasActions, onBack: () -> Unit) {
    if (item == null || list == null) {
        NotFound("Item não encontrado.", onBack)
        return
    }
    var menu by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val modelo = list.tipo
    val ficha = item.ficha
    val tint = projectColor(list.color)
    val fetching = item.id in state.fetching
    val context = LocalPlatformContext.current
    if (state.fichaFor == item.id) {
        FichaSearch(state, item, list, on)
        return
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp).testTag("item-page"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                list.name,
                color = TextSecondary,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            if (fetching) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = TextSecondary)
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(Res.drawable.ic_more), contentDescription = "Opções do item", tint = TextPrimary)
                }
                AppMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (ficha != null && (ficha.source != FONTE_LINK || ficha.url != null)) {
                        AppMenuItem("Atualizar ficha", icon = Res.drawable.ic_refresh, detail = "De novo de ${fonteLabel(ficha.source)}", onClick = {
                            menu = false
                            on.refreshFicha(item.id)
                        })
                    }
                    if (modelo != null) {
                        AppMenuItem(if (ficha == null) "Procurar ficha" else "Trocar de ficha", icon = Res.drawable.ic_search, onClick = {
                            menu = false
                            on.findFicha(item.id)
                        })
                    }
                    AppMenuItem("Mover para outra lista", icon = Res.drawable.ic_layers, enabled = state.lists.size > 1, onClick = {
                        menu = false
                        moving = true
                    })
                    AppMenuDivider()
                    AppMenuItem("Apagar", icon = Res.drawable.ic_delete, destructive = true, onClick = {
                        menu = false
                        deleting = true
                    })
                }
            }
            CloseButton(onClick = onBack)
        }
        Header(item, list, tint, onOpen = { url -> openUri(context, url) }, on = on)
        if (modelo != null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Label("Estado")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    modelo.estados.forEach { estado ->
                        PickChip(
                            estado.label,
                            onClick = { on.status(item.id, estado.key) },
                            active = item.status == estado.key,
                            icon = if (item.status == estado.key) Res.drawable.ic_check else null,
                            modifier = Modifier.testTag("estado-${estado.key}"),
                        )
                    }
                }
                item.doneOn?.takeIf { item.status == ESTADO_FEITO }?.let { day ->
                    runCatching { LocalDate.parse(day) }.getOrNull()?.let {
                        Text("${modelo.estado(ESTADO_FEITO)?.label} a ${ptShortDate(it)}", color = TextTertiary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Label("A tua nota")
                RatingRow(item.rating) { on.rating(item.id, it) }
            }
            modelo.unidade?.let { unidade -> ProgressRow(unidade, item, onChange = { on.progress(item.id, it) }) }
        } else {
            DoneButton(item.done) { on.toggle(item.id) }
        }
        var note by remember(item.id) { mutableStateOf(item.note) }
        OutlinedTextField(
            value = note,
            onValueChange = {
                note = it
                on.note(item.id, it)
            },
            label = { Text("Notas") },
            placeholder = { Text(if (modelo != null) "O que achaste, com quem viste…" else "Quantidade, marca, onde comprar…") },
            minLines = 2,
            shape = RoundedCornerShape(20.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().testTag("item-notas"),
        )
        ficha?.synopsis?.let { Synopsis(it) }
        if (modelo != null && ficha == null) {
            Surface(shape = RoundedCornerShape(24.dp), color = CardColor, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Sem ficha", color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Procura «${item.title}» nos sites de ${modelo.label.lowercase()} para juntar a capa, o ano e a sinopse.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    GlowButton(onClick = { on.findFicha(item.id) }, modifier = Modifier.testTag("procurar-ficha")) {
                        Text("Procurar ficha")
                    }
                }
            }
        }
        Text(
            listOfNotNull(
                runCatching { LocalDate.parse(item.addedOn) }.getOrNull()?.let { "Adicionado a ${ptShortDate(it)}" },
                ficha?.takeIf { it.source != FONTE_LINK }?.let { "Ficha: ${fonteLabel(it.source)}" },
            ).joinToString(" · "),
            color = TextTertiary,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
    if (moving) {
        MoveDialog(state.lists.filterNot { it.id == list.id }, onDismiss = { moving = false }) { target ->
            moving = false
            on.moveItem(item.id, target)
        }
    }
    if (deleting) {
        DeleteDialog(
            title = "Apagar?",
            body = "«${item.title.ifBlank { "Item" }}» sai de «${list.name}».",
            onDismiss = { deleting = false },
            onConfirm = {
                deleting = false
                on.deleteItem(item.id)
            },
        )
    }
}

/** The cover beside the title, the year and who made it, the genres and the way to the site. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Header(item: Item, list: Lista, tint: Color, onOpen: (String) -> Unit, on: ListasActions) {
    val ficha = item.ficha
    val collection = list.tipo != null
    // A record found later (a link read, a ficha joined) brings its own title.
    var title by remember(item.id, item.ficha) { mutableStateOf(item.title) }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (collection || ficha?.image != null) {
            Capa(
                ficha,
                item.title,
                tint,
                RoundedCornerShape(18.dp),
                Modifier.width(if (collection) 120.dp else 88.dp).aspectRatio(if (collection) 2f / 3f else 1f),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PlainField(
                value = title,
                onValueChange = {
                    title = it
                    on.rename(item.id, it)
                },
                placeholder = "Nome",
                style = MaterialTheme.typography.headlineSmall,
                color = if (item.done) TextSecondary else TextPrimary,
                modifier = Modifier.fillMaxWidth().testTag("item-nome"),
            )
            ficha?.originalTitle?.let { Text(it, color = TextTertiary, style = MaterialTheme.typography.bodySmall) }
            val line = listOfNotNull(ficha?.year?.toString(), ficha?.subtitle).joinToString(" · ")
            if (line.isNotEmpty()) Text(line, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
            ficha?.total?.let { total ->
                list.tipo?.let { modelo ->
                    val word = when (modelo) {
                        Modelo.SERIES, Modelo.ANIME -> if (total == 1) "episódio" else "episódios"
                        Modelo.LIVROS -> if (total == 1) "página" else "páginas"
                        Modelo.MUSICA -> if (total == 1) "faixa" else "faixas"
                        else -> null
                    }
                    if (word != null) Text("$total $word", color = TextTertiary, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (ficha != null && ficha.genres.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ficha.genres.take(3).forEach { genre ->
                        Text(
                            genre,
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.clip(ChipShape).background(SurfaceHigh).padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            ficha?.url?.let { url ->
                Surface(
                    onClick = { onOpen(url) },
                    shape = ChipShape,
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.heightIn(min = 40.dp).testTag("abrir-site"),
                ) {
                    Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (ficha.source == FONTE_LINK) hostOf(url) else "Abrir no ${fonteLabel(ficha.source)}",
                            color = TextPrimary,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(painterResource(Res.drawable.ic_open), contentDescription = null, tint = TextSecondary, modifier = Modifier.padding(start = 6.dp).size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, color = TextSecondary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 4.dp))
}

/** Five stars: a tap gives that many, a tap on the last one given takes them away. */
@Composable
private fun RatingRow(rating: Int?, onRate: (Int?) -> Unit) {
    Row(Modifier.testTag("nota")) {
        (1..5).forEach { star ->
            val lit = rating != null && star <= rating
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onRate(if (rating == star) null else star) }
                    .semantics { contentDescription = if (star == 1) "1 estrela" else "$star estrelas" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(if (lit) Res.drawable.ic_star else Res.drawable.ic_star_outline),
                    contentDescription = null,
                    tint = if (lit) FoodStart else TextTertiary,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

/** "Episódio 5 de 28" with − and +; reaching the last one finishes it. */
@Composable
private fun ProgressRow(unidade: String, item: Item, onChange: (Int) -> Unit) {
    val value = item.progress ?: 0
    val total = item.ficha?.total
    Surface(shape = RoundedCornerShape(24.dp), color = CardColor, modifier = Modifier.fillMaxWidth().testTag("progresso")) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(unidade, color = TextSecondary, style = MaterialTheme.typography.labelLarge)
                Text(
                    if (total != null && total > 0) "$value de $total" else if (value == 0) "Ainda não começaste" else value.toString(),
                    color = TextPrimary,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            StepButton(Res.drawable.ic_remove, "Menos um", enabled = value > 0) { onChange(value - 1) }
            Spacer(Modifier.width(8.dp))
            StepButton(Res.drawable.ic_add, "Mais um", enabled = total == null || value < total, primary = true) { onChange(value + 1) }
        }
    }
}

@Composable
private fun StepButton(
    icon: org.jetbrains.compose.resources.DrawableResource,
    label: String,
    enabled: Boolean,
    primary: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (primary && enabled) Lime else SurfaceHigh,
        modifier = Modifier.size(48.dp).semantics { contentDescription = label },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = when {
                    !enabled -> TextTertiary
                    primary -> Ink
                    else -> TextPrimary
                },
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** A simple item's tick, as a pill: an outline that asks, lime once done. */
@Composable
private fun DoneButton(done: Boolean, onToggle: () -> Unit) {
    Surface(
        onClick = onToggle,
        shape = ChipShape,
        color = if (done) Lime else Color.Transparent,
        border = if (done) null else BorderStroke(1.dp, TextTertiary),
        modifier = Modifier.heightIn(min = 44.dp).testTag("item-feito"),
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(painterResource(Res.drawable.ic_check), contentDescription = null, tint = if (done) Ink else TextSecondary, modifier = Modifier.size(18.dp))
            Text(if (done) "Feito" else "Marcar como feito", color = if (done) Ink else TextPrimary, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** The synopsis: six lines, all of it on a tap. */
@Composable
private fun Synopsis(text: String) {
    var open by remember(text) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = if (open) "Mostrar menos" else "Mostrar tudo") { open = !open },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Label("Sinopse")
        Text(
            text,
            color = TextSecondary,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (open) Int.MAX_VALUE else 6,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/** The search for an item's record, in its own page: its title already typed. */
@Composable
private fun FichaSearch(state: ListasUi, item: Item, list: Lista, on: ListasActions) {
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 8.dp).testTag("procurar-ficha-page")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Ficha de «${item.title}»", color = TextPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Um toque no resultado certo junta-o a este item.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            CloseButton(onClick = on::cancelFicha)
        }
        AddField(
            query = state.busca.query,
            hint = list.tipo?.hint ?: "Procurar",
            simple = false,
            loading = state.busca.loading,
            onChange = on::search,
            onAdd = {},
            onClear = { on.search("") },
            modifier = Modifier.padding(top = 12.dp),
        )
        SearchResults(state, list, on, forItem = item)
    }
}

@Composable
private fun MoveDialog(lists: List<Lista>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    DismissDialog(
        onDismiss = onDismiss,
        title = "Mover para",
        dismiss = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    ) {
        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            lists.forEach { target ->
                ChoiceRow(
                    title = target.name,
                    detail = target.tipo?.label ?: "Lista simples",
                    leading = { ListaTile(target, size = 32.dp) },
                    onClick = { onPick(target.id) },
                )
            }
        }
    }
}

/** A text field with no box around it: the text sits in the page, with a hint while it is empty. */
@Composable
private fun PlainField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = style.copy(color = color),
        cursorBrush = SolidColor(Lime),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = modifier.semantics { contentDescription = placeholder },
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(placeholder, color = TextTertiary, style = style, maxLines = 1)
                inner()
            }
        },
    )
}

