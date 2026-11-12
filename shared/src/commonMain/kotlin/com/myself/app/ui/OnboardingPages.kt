package com.myself.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myself.app.resources.Res
import com.myself.app.resources.ic_check
import com.myself.app.resources.ic_fitness
import com.myself.app.resources.ic_health
import com.myself.app.resources.ic_level
import com.myself.app.resources.ic_more
import com.myself.app.resources.ic_nutri
import com.myself.app.ui.theme.Background
import com.myself.app.ui.theme.BodyStart
import com.myself.app.ui.theme.ChipShape
import com.myself.app.ui.theme.DateWheelPicker
import com.myself.app.ui.theme.FoodStart
import com.myself.app.ui.theme.Hairline
import com.myself.app.ui.theme.HeartStart
import com.myself.app.ui.theme.IconPill
import com.myself.app.ui.theme.Ink
import com.myself.app.ui.theme.Lilac
import com.myself.app.ui.theme.Lime
import com.myself.app.ui.theme.RulerPicker
import com.myself.app.ui.theme.Surface
import com.myself.app.ui.theme.SurfaceHigh
import com.myself.app.ui.theme.SurfaceLow
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import com.myself.app.ui.theme.TextTertiary
import com.myself.app.ui.theme.WheelPicker
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** "Como te *chamas*?": the word between asterisks is drawn in lime. */
internal fun accentTitle(text: String, accent: Color = Lime): AnnotatedString = buildAnnotatedString {
    text.split('*').forEachIndexed { i, part ->
        if (i % 2 == 1) withStyle(SpanStyle(color = accent)) { append(part) } else append(part)
    }
}

/** Title with its accent word and the grey line that says why we ask. */
@Composable
internal fun QuestionHeader(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            accentTitle(title),
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 30.sp, lineHeight = 36.sp),
            color = TextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(10.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 340.dp),
        )
    }
}

/**
 * A question screen: header at the top, the input centred in the space that is left
 * (or just under the header with [top], for a text field the keyboard will crowd).
 */
@Composable
private fun QuestionPage(title: String, subtitle: String, top: Boolean = false, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(12.dp))
        QuestionHeader(title, subtitle)
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(top = if (top) 40.dp else 12.dp, bottom = 12.dp),
            contentAlignment = if (top) Alignment.TopCenter else Alignment.Center,
        ) {
            content()
        }
    }
}

@Composable
internal fun WelcomePage() {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 360.dp)
            WelcomeArt(Modifier.size(side))
        }
        Text(
            "Olá!",
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 44.sp, lineHeight = 50.sp),
            color = Lime,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(6.dp))
        Text("Bem-vindo ao Myself", style = MaterialTheme.typography.headlineSmall, color = TextPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        Text(
            "Treino, nutrição, mente e saúde num só sítio, com uma cópia de tudo no teu NAS.",
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 330.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Umas perguntas rápidas e fica à tua medida.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextTertiary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 330.dp),
        )
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
internal fun NamePage(name: String, onName: (String) -> Unit, onDone: () -> Unit) {
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    // Opens the keyboard once the screen has slid in.
    LaunchedEffect(Unit) {
        delay(360)
        runCatching { focus.requestFocus() }
    }
    QuestionPage("Como te *chamas*?", "Usamos o teu primeiro nome para te cumprimentar no ecrã inicial.", top = true) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            NameField(name, onName, onDone, focus, focused) { focused = it }
            Spacer(Modifier.height(32.dp))
            // A preview of the greeting on the home screen, as it will read.
            Text("No ecrã inicial", style = MaterialTheme.typography.labelMedium, color = TextTertiary)
            Spacer(Modifier.height(6.dp))
            val first = name.trim().substringBefore(' ').replace("*", "")
            Text(
                accentTitle(if (first.isEmpty()) greetingNow() else "${greetingNow()}, *$first*"),
                style = MaterialTheme.typography.headlineSmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun NameField(
    name: String,
    onName: (String) -> Unit,
    onDone: () -> Unit,
    focus: FocusRequester,
    focused: Boolean,
    onFocused: (Boolean) -> Unit,
) {
    val border by animateColorAsState(if (focused) Lime else Hairline, tween(180), label = "nameBorder")
    BasicTextField(
        value = name,
        onValueChange = { onName(it.take(60)) },
        singleLine = true,
        textStyle = MaterialTheme.typography.titleLarge.copy(color = TextPrimary, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(Lime),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { onDone() }),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focus)
            .onFocusChanged { onFocused(it.isFocused) }
            .semantics { contentDescription = "Nome" },
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 68.dp)
                    .clip(ChipShape)
                    .background(SurfaceLow)
                    .border(1.5.dp, border, ChipShape)
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (name.isEmpty()) {
                    Text("O teu nome", style = MaterialTheme.typography.titleLarge, color = TextTertiary, textAlign = TextAlign.Center)
                }
                inner()
            }
        },
    )
}

@Composable
internal fun SexPage(sex: String, greetName: String, onPick: (String) -> Unit, onPreferNot: () -> Unit) {
    val first = greetName.trim().substringBefore(' ')
    val hello = if (first.isEmpty()) "" else "Prazer, $first! "
    QuestionPage("Fala-nos de *ti*", "${hello}Ajuda a acertar as calorias, a proteína e as cargas de treino.") {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val circle = minOf(164.dp, (maxHeight - 72.dp) / 2)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SexCircle("Masculino", male = true, tint = BodyStart, selected = sex == "M", dimmed = sex == "F", size = circle) { onPick("M") }
                SexCircle("Feminino", male = false, tint = Lilac, selected = sex == "F", dimmed = sex == "M", size = circle) { onPick("F") }
                TextButton(onClick = onPreferNot, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Prefiro não dizer", color = TextSecondary, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun SexCircle(label: String, male: Boolean, tint: Color, selected: Boolean, dimmed: Boolean, size: Dp, onClick: () -> Unit) {
    val scale by animateFloatAsState(if (selected) 1.06f else 1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow), label = "sexScale")
    val fill by animateColorAsState(if (selected) tint else Surface, tween(220), label = "sexFill")
    val ink by animateColorAsState(if (selected) Ink else tint, tween(220), label = "sexInk")
    val text by animateColorAsState(if (selected) Ink else TextPrimary, tween(220), label = "sexText")
    val fade by animateFloatAsState(if (dimmed) 0.55f else 1f, tween(220), label = "sexDim")
    Box(
        Modifier
            .size(size)
            .scale(scale)
            .graphicsLayer { alpha = fade }
            .clip(CircleShape)
            .background(fill)
            .border(1.5.dp, if (selected) Color.Transparent else tint.copy(alpha = 0.35f), CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SexSymbol(male, ink, Modifier.size(size * 0.3f))
            Text(label, color = text, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** ♂ / ♀ drawn with lines, so they look the same on every phone and font. */
@Composable
private fun SexSymbol(male: Boolean, colour: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val stroke = (w * 0.085f).coerceAtLeast(2.dp.toPx())
        val ring = Stroke(stroke, cap = StrokeCap.Round)
        if (male) {
            val c = Offset(w * 0.42f, w * 0.58f)
            val r = w * 0.27f
            drawCircle(colour, r, c, style = ring)
            val from = c + Offset(r * 0.7071f, -r * 0.7071f)
            val tip = Offset(w * 0.9f, w * 0.1f)
            drawLine(colour, from, tip, stroke, StrokeCap.Round)
            drawLine(colour, tip, tip + Offset(-w * 0.3f, 0f), stroke, StrokeCap.Round)
            drawLine(colour, tip, tip + Offset(0f, w * 0.3f), stroke, StrokeCap.Round)
        } else {
            val c = Offset(w * 0.5f, w * 0.36f)
            val r = w * 0.27f
            drawCircle(colour, r, c, style = ring)
            drawLine(colour, Offset(c.x, c.y + r), Offset(c.x, w * 0.98f), stroke, StrokeCap.Round)
            drawLine(colour, Offset(w * 0.32f, w * 0.79f), Offset(w * 0.68f, w * 0.79f), stroke, StrokeCap.Round)
        }
    }
}

@Composable
internal fun BirthPage(date: LocalDate, today: LocalDate, onDate: (LocalDate) -> Unit, onTick: () -> Unit) {
    val range = remember(today) { birthRange(today) }
    QuestionPage("Quando *nasceste*?", "A tua idade ajuda a ajustar as metas de calorias e de treino.") {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            DateWheelPicker(
                date = date,
                onDateChange = onDate,
                earliest = range.start,
                latest = range.endInclusive,
                modifier = Modifier.fillMaxWidth(),
                onTick = onTick,
            )
            Text(
                ageLabel(ageOn(date, today)),
                color = Ink,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .clip(ChipShape)
                    .background(Lilac)
                    .padding(horizontal = 18.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
internal fun WeightPage(kg: Float, onKg: (Float) -> Unit) {
    QuestionPage("Qual é o teu *peso*?", "Serve para as metas de proteína e para veres a tua evolução.") {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    weightShown(kg),
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 76.sp, lineHeight = 80.sp),
                    color = TextPrimary,
                    modifier = Modifier.alignByBaseline(),
                )
                Text(
                    " kg",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Lime,
                    modifier = Modifier.alignByBaseline(),
                )
            }
            Spacer(Modifier.height(28.dp))
            RulerPicker(
                value = kg,
                onValueChange = onKg,
                min = WEIGHT_MIN,
                max = WEIGHT_MAX,
                step = WEIGHT_STEP,
                label = "Peso",
                valueText = { "${weightShown(it)} kg" },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Text("Arrasta a régua", color = TextTertiary, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
internal fun HeightPage(cm: Int, onCm: (Int) -> Unit, onTick: () -> Unit) {
    val items = remember { HEIGHT_RANGE.map { it.toString() } }
    QuestionPage("Qual é a tua *altura*?", "Junto com o peso, ajuda a calcular as calorias de que precisas.") {
        WheelPicker(
            items = items,
            selectedIndex = heightIndex(cm),
            onSelect = { onCm(heightAt(it)) },
            label = "Altura",
            suffix = "cm",
            itemHeight = 60.dp,
            textStyle = MaterialTheme.typography.displaySmall,
            modifier = Modifier.fillMaxWidth(),
            onTick = onTick,
        )
    }
}

private data class GoalCardInfo(val title: String, val detail: String, val icon: DrawableResource, val tint: Color)

private val GOAL_CARDS = listOf(
    GoalCardInfo("Ganhar músculo", "Mais massa muscular.", Res.drawable.ic_fitness, Lime),
    GoalCardInfo("Perder gordura", "Sem perder o músculo.", Res.drawable.ic_nutri, FoodStart),
    GoalCardInfo("Ganhar força", "Levantar mais peso.", Res.drawable.ic_level, Lilac),
    GoalCardInfo("Manter a forma", "Treino, comida e descanso.", Res.drawable.ic_health, HeartStart),
    GoalCardInfo(GOAL_OTHER, "Escreve o teu objetivo.", Res.drawable.ic_more, BodyStart),
)

@Composable
internal fun GoalPage(choice: String, other: String, onChoice: (String) -> Unit, onOther: (String) -> Unit, onDone: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(12.dp))
        QuestionHeader("Qual é o teu *objetivo*?", "Escolhe o que mais te importa agora. Podes mudar quando quiseres.")
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val minHeight = maxHeight
            val scroll = rememberScrollState()
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .heightIn(min = minHeight)
                    .padding(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            ) {
                GOAL_CARDS.forEach { card ->
                    GoalCard(card, selected = choice == card.title, onClick = { onChoice(card.title) }) {
                        if (card.title == GOAL_OTHER) OtherGoalField(other, onOther, onDone)
                    }
                }
            }
            // Fades the cut-off card when there is more to scroll, on small phones.
            if (scroll.canScrollForward) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(28.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Background))),
                )
            }
        }
    }
}

@Composable
private fun GoalCard(card: GoalCardInfo, selected: Boolean, onClick: () -> Unit, extra: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val border by animateColorAsState(if (selected) Lime else Hairline, tween(180), label = "goalBorder")
    val fill by animateColorAsState(if (selected) Lime.copy(alpha = 0.1f) else Surface, tween(180), label = "goalFill")
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(fill)
            .border(if (selected) 2.dp else 1.dp, border, shape)
            .animateContentSize(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IconPill(card.icon, card.tint, size = 44.dp)
            Column(Modifier.weight(1f)) {
                Text(card.title, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                Text(card.detail, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            RadioMark(selected)
        }
        AnimatedVisibility(selected, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) { extra() }
        }
    }
}

@Composable
private fun OtherGoalField(value: String, onValue: (String) -> Unit, onDone: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(200)
        runCatching { focus.requestFocus() }
    }
    BasicTextField(
        value = value,
        onValueChange = { onValue(it.take(80)) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
        cursorBrush = SolidColor(Lime),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "O teu objetivo" },
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceLow)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                if (value.isEmpty()) Text("Ex.: correr uma meia maratona", color = TextTertiary, style = MaterialTheme.typography.bodyLarge)
                inner()
            }
        },
    )
}

@Composable
private fun RadioMark(selected: Boolean) {
    val fill by animateColorAsState(if (selected) Lime else Color.Transparent, tween(180), label = "radio")
    Box(
        Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(fill)
            .border(2.dp, if (selected) Lime else SurfaceHigh, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(painterResource(Res.drawable.ic_check), contentDescription = null, tint = Ink, modifier = Modifier.size(16.dp))
    }
}

/** The NAS form, as before: address, DSM user and password, base folder, device name. */
@Composable
internal fun NasPage(
    url: String,
    onUrl: (String) -> Unit,
    user: String,
    onUser: (String) -> Unit,
    password: String,
    onPassword: (String) -> Unit,
    base: String,
    onBase: (String) -> Unit,
    device: String,
    onDevice: (String) -> Unit,
) {
    var showPassword by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(0.dp))
        QuestionHeader("Liga o teu *NAS*", "Opcional. Guarda uma cópia dos teus dados no teu NAS Synology. Sem NAS, tudo fica só neste telemóvel.")
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            url, onUrl,
            label = { Text("Endereço do NAS") },
            placeholder = { Text("https://nas.example.com:5001") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            user, onUser,
            label = { Text("Utilizador DSM") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            password, onPassword,
            label = { Text("Palavra-passe DSM") },
            singleLine = true,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
            trailingIcon = {
                TextButton(onClick = { showPassword = !showPassword }) { Text(if (showPassword) "Ocultar" else "Mostrar") }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            base, onBase,
            label = { Text("Pasta base") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            device, onDevice,
            label = { Text("Nome do dispositivo") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
    }
}
