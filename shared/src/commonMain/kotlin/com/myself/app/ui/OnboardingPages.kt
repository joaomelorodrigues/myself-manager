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
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import com.myself.app.modules.AppModule
import com.myself.app.modules.Modules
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
import androidx.compose.ui.autofill.ContentType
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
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

/** "What's your *name*?": the word between asterisks is drawn in lime. */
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
            "Hello!",
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 44.sp, lineHeight = 50.sp),
            color = Lime,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(6.dp))
        Text("Welcome to Myself", style = MaterialTheme.typography.headlineSmall, color = TextPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        Text(
            "Workouts, nutrition, mind and health in one place, with a copy of everything on your NAS.",
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 330.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "A few quick questions and it's made to fit you.",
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
    QuestionPage("What's your *name*?", "We use your first name to greet you on the home screen.", top = true) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            NameField(name, onName, onDone, focus, focused) { focused = it }
            Spacer(Modifier.height(32.dp))
            // A preview of the greeting on the home screen, as it will read.
            Text("On the home screen", style = MaterialTheme.typography.labelMedium, color = TextTertiary)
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
            .semantics { contentDescription = "Name" },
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
                    Text("Your name", style = MaterialTheme.typography.titleLarge, color = TextTertiary, textAlign = TextAlign.Center)
                }
                inner()
            }
        },
    )
}

@Composable
internal fun SexPage(sex: String, greetName: String, onPick: (String) -> Unit, onPreferNot: () -> Unit) {
    val first = greetName.trim().substringBefore(' ')
    val hello = if (first.isEmpty()) "" else "Nice to meet you, $first! "
    QuestionPage("Tell us about *you*", "${hello}It helps get calories, protein and training loads right.") {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val circle = minOf(164.dp, (maxHeight - 72.dp) / 2)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SexCircle("Male", male = true, tint = BodyStart, selected = sex == "M", dimmed = sex == "F", size = circle) { onPick("M") }
                SexCircle("Female", male = false, tint = Lilac, selected = sex == "F", dimmed = sex == "M", size = circle) { onPick("F") }
                TextButton(onClick = onPreferNot, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Prefer not to say", color = TextSecondary, style = MaterialTheme.typography.labelLarge)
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
    QuestionPage("When were you *born*?", "Your age helps set calorie and training targets.") {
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

/**
 * The weight on a ruler. Tapping the big number (or "type your weight") turns it into a
 * field: [typed] is the text in it, null while the number is shown. [onTyped] gets
 * each edit (and the current value when typing starts); [problem] is the line in red
 * under a number that cannot be used; [onTypedDone] is OK on the keyboard or the page.
 */
@Composable
internal fun WeightPage(
    kg: Float,
    onKg: (Float) -> Unit,
    typed: String? = null,
    onTyped: (String) -> Unit = {},
    problem: String? = null,
    onTypedDone: () -> Unit = {},
) {
    QuestionPage("What's your *weight*?", "It sets protein targets and lets you see your progress.") {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val big = MaterialTheme.typography.displaySmall.copy(fontSize = 76.sp, lineHeight = 80.sp)
            val unit = MaterialTheme.typography.headlineSmall
            if (typed == null) {
                Row(
                    Modifier
                        .clip(NumberShape)
                        .clickable(onClickLabel = "Type the weight", role = Role.Button) { onTyped(weightShown(kg)) }
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(weightShown(kg), style = big, color = TextPrimary, modifier = Modifier.alignByBaseline())
                    Text(" kg", style = unit, color = Lime, modifier = Modifier.alignByBaseline())
                }
            } else {
                NumberEntry(
                    text = typed,
                    onText = onTyped,
                    allowed = ::weightInputAllowed,
                    onDone = onTypedDone,
                    label = "Weight in kilograms",
                    unit = " kg",
                    keyboardType = KeyboardType.Decimal,
                    style = big,
                    unitStyle = unit,
                    framed = true,
                )
            }
            Spacer(Modifier.height(24.dp))
            RulerPicker(
                value = kg,
                onValueChange = onKg,
                min = WEIGHT_MIN,
                max = WEIGHT_MAX,
                step = WEIGHT_STEP,
                label = "Weight",
                valueText = { "${weightShown(it)} kg" },
                modifier = Modifier.fillMaxWidth(),
            )
            TypingLine(
                typing = typed != null,
                hint = "Drag the ruler or",
                link = "type your weight",
                onLink = { onTyped(weightShown(kg)) },
                range = "Between 30 and 200 kg",
                problem = problem,
                onDone = onTypedDone,
            )
        }
    }
}

/**
 * The height on a wheel. Tapping the centred row (or "type your height") puts a field
 * over it, with the same [typed], [onTyped], [problem] and [onTypedDone] as [WeightPage];
 * the wheel turns under the field to each height that can be used.
 */
@Composable
internal fun HeightPage(
    cm: Int,
    onCm: (Int) -> Unit,
    onTick: () -> Unit,
    typed: String? = null,
    onTyped: (String) -> Unit = {},
    problem: String? = null,
    onTypedDone: () -> Unit = {},
) {
    val items = remember { HEIGHT_RANGE.map { it.toString() } }
    val rowHeight = 60.dp
    QuestionPage("What's your *height*?", "With your weight, it helps work out the calories you need.") {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // The wheel gives way first when the keyboard leaves little room.
            Box(Modifier.weight(1f, fill = false), contentAlignment = Alignment.Center) {
                WheelPicker(
                    items = items,
                    selectedIndex = heightIndex(cm),
                    onSelect = { onCm(heightAt(it)) },
                    label = "Height",
                    suffix = "cm",
                    itemHeight = rowHeight,
                    textStyle = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.fillMaxWidth(),
                    onTick = onTick,
                    onCentreTap = { onTyped(cm.toString()) },
                )
                if (typed != null) {
                    // Covers the centred row, between the wheel's two lime lines.
                    Box(
                        Modifier
                            .fillMaxWidth(0.72f)
                            .height(rowHeight - 8.dp)
                            .background(MaterialTheme.colorScheme.background)
                            .clip(RoundedCornerShape(16.dp))
                            .background(SurfaceLow),
                        contentAlignment = Alignment.Center,
                    ) {
                        NumberEntry(
                            text = typed,
                            onText = onTyped,
                            allowed = ::heightInputAllowed,
                            onDone = onTypedDone,
                            label = "Height in centimetres",
                            unit = " cm",
                            keyboardType = KeyboardType.Number,
                            style = MaterialTheme.typography.displaySmall,
                            unitStyle = MaterialTheme.typography.titleMedium,
                            framed = false,
                        )
                    }
                }
            }
            TypingLine(
                typing = typed != null,
                hint = "Spin the wheel or",
                link = "type your height",
                onLink = { onTyped(cm.toString()) },
                range = "Between 120 and 220 cm",
                problem = problem,
                onDone = onTypedDone,
            )
        }
    }
}

private val NumberShape = RoundedCornerShape(24.dp)

/**
 * A big number turned into a field: the value is selected at first, so typing replaces
 * it, and the unit sits right after the digits. It opens the keyboard by itself. Edits
 * that [allowed] refuses (a letter, a fourth digit) are ignored.
 */
@Composable
private fun NumberEntry(
    text: String,
    onText: (String) -> Unit,
    allowed: (String) -> Boolean,
    onDone: () -> Unit,
    label: String,
    unit: String,
    keyboardType: KeyboardType,
    style: TextStyle,
    unitStyle: TextStyle,
    framed: Boolean,
) {
    val focus = remember { FocusRequester() }
    var field by remember { mutableStateOf(TextFieldValue(text, TextRange(0, text.length))) }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val textStyle = style.copy(color = TextPrimary, textAlign = TextAlign.Center)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // As wide as the digits (a "0" when empty), so the unit follows them as they grow.
    val width = with(density) { measurer.measure(field.text.ifEmpty { "0" }, textStyle).size.width.toDp() } + 4.dp
    BasicTextField(
        value = field,
        onValueChange = { next ->
            if (allowed(next.text)) {
                field = next
                if (next.text != text) onText(next.text)
            }
        },
        singleLine = true,
        textStyle = textStyle,
        cursorBrush = SolidColor(Lime),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = keyboardType,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.focusRequester(focus).semantics { contentDescription = label },
        decorationBox = { inner ->
            Row(
                if (framed) {
                    Modifier
                        .clip(NumberShape)
                        .background(SurfaceLow)
                        .border(1.5.dp, Lime, NumberShape)
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                } else {
                    Modifier
                },
                verticalAlignment = Alignment.Bottom,
            ) {
                Box(Modifier.width(width).alignByBaseline()) { inner() }
                Text(unit, style = unitStyle, color = Lime, maxLines = 1, modifier = Modifier.alignByBaseline())
            }
        },
    )
}

/**
 * Under the ruler or the wheel: "Drag the ruler or *type your weight*" while the picker
 * is in use; the range (or what is wrong) and OK while typing. OK matters on iPhone,
 * whose number pads have no return key.
 */
@Composable
private fun TypingLine(
    typing: Boolean,
    hint: String,
    link: String,
    onLink: () -> Unit,
    range: String,
    problem: String?,
    onDone: () -> Unit,
) {
    Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!typing) {
            Text(hint, color = TextTertiary, style = MaterialTheme.typography.labelMedium)
            LinkText(link, onLink)
        } else {
            Text(
                problem ?: range,
                color = if (problem != null) HeartStart else TextTertiary,
                style = if (problem != null) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.labelMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            LinkText("OK", onDone)
        }
    }
}

/** A short lime action inside a line of text, with a 48dp touch target. */
@Composable
private fun LinkText(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(ChipShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Lime, style = MaterialTheme.typography.labelLarge)
    }
}

private data class GoalCardInfo(val title: String, val detail: String, val icon: DrawableResource, val tint: Color)

private val GOAL_CARDS = listOf(
    GoalCardInfo(GOAL_OPTIONS[0], "More muscle mass.", Res.drawable.ic_fitness, Lime),
    GoalCardInfo(GOAL_OPTIONS[1], "Without losing muscle.", Res.drawable.ic_nutri, FoodStart),
    GoalCardInfo(GOAL_OPTIONS[2], "Lift more weight.", Res.drawable.ic_level, Lilac),
    GoalCardInfo(GOAL_OPTIONS[3], "Training, food and rest.", Res.drawable.ic_health, HeartStart),
    GoalCardInfo(GOAL_OTHER, "Type your goal.", Res.drawable.ic_more, BodyStart),
)

@Composable
internal fun GoalPage(choice: String, other: String, onChoice: (String) -> Unit, onOther: (String) -> Unit, onDone: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(12.dp))
        QuestionHeader("What's your *goal*?", "Pick what matters most to you now. You can change it any time.")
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
        modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Your goal" },
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceLow)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                if (value.isEmpty()) Text("E.g. run a half marathon", color = TextTertiary, style = MaterialTheme.typography.bodyLarge)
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

/**
 * Which modules to use: every module the app has, with its icon and what it does, all on until
 * turned off here (or later in Settings → Modules). [off] holds the ids turned off.
 */
@Composable
internal fun ModulesPage(off: Set<String>, onToggle: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(12.dp))
        QuestionHeader("What will you *use*?", "Each part of Myself is a module. Keep the ones you want; you can change them any time in Settings.")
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
                Modules.all.forEach { module ->
                    ModuleChoice(module, on = module.id !in off, onClick = { onToggle(module.id) })
                }
            }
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
private fun ModuleChoice(module: AppModule, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val border by animateColorAsState(if (on) Lime else Hairline, tween(180), label = "moduleBorder")
    val fill by animateColorAsState(if (on) Lime.copy(alpha = 0.1f) else Surface, tween(180), label = "moduleFill")
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(fill)
            .border(if (on) 2.dp else 1.dp, border, shape)
            .heightIn(min = 68.dp)
            .toggleable(value = on, role = Role.Checkbox, onValueChange = { onClick() })
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconPill(module.icon, module.tint, size = 44.dp)
        Column(Modifier.weight(1f)) {
            Text(module.title, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            Text(module.summary, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
        RadioMark(on)
    }
}

/**
 * The NAS form, as before: address, DSM user and password, base folder, device name.
 * The fields stay put but cannot be edited while the app signs in ([enabled] false).
 * [keeps] names the modules that keep a copy there.
 */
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
    enabled: Boolean = true,
    keeps: List<String> = emptyList(),
) {
    var showPassword by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(0.dp))
        QuestionHeader(
            "Connect your *NAS*",
            if (keeps.isEmpty()) {
                "Optional. Keeps a copy of your data on your Synology NAS. Without a NAS, everything stays on this phone."
            } else {
                "Optional. ${joinTitles(keeps)} keep${if (keeps.size == 1) "s" else ""} a copy on your Synology NAS. Without a NAS, everything stays on this phone."
            },
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            url, onUrl,
            enabled = enabled,
            label = { Text("NAS address") },
            placeholder = { Text("https://nas.example.com:5001") },
            singleLine = true,
            keyboardOptions = NasKeyboards.address(),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            user, onUser,
            enabled = enabled,
            label = { Text("DSM username") },
            singleLine = true,
            keyboardOptions = NasKeyboards.user(),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            password, onPassword,
            enabled = enabled,
            label = { Text("DSM password") },
            singleLine = true,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = NasKeyboards.password(),
            trailingIcon = {
                TextButton(onClick = { showPassword = !showPassword }) { Text(if (showPassword) "Hide" else "Show") }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            base, onBase,
            enabled = enabled,
            label = { Text("Base folder") },
            singleLine = true,
            keyboardOptions = NasKeyboards.folder(),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            device, onDevice,
            enabled = enabled,
            label = { Text("Device name") },
            singleLine = true,
            keyboardOptions = NasKeyboards.device(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
    }
}

const val NAS_CODE_LENGTH = 6

/**
 * The NAS screen once DSM asks for a one-time code: six boxes for the code from the
 * authenticator app. [onSubmit] runs on the keyboard's OK once all six digits are in.
 */
@Composable
internal fun NasCodePage(
    code: String,
    onCode: (String) -> Unit,
    onSubmit: () -> Unit,
    onEdit: () -> Unit,
    enabled: Boolean = true,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(12.dp))
        QuestionHeader(
            "Just the *code* left",
            "Type the code from your authenticator app. We only ask this once: after that, this phone is trusted on the NAS.",
        )
        Spacer(Modifier.height(32.dp))
        CodeField(code, onCode, onSubmit, enabled)
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onEdit, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Change the NAS details", color = TextSecondary, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun CodeField(code: String, onCode: (String) -> Unit, onSubmit: () -> Unit, enabled: Boolean) {
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    // Opens the number pad once the code screen has faded in.
    LaunchedEffect(Unit) {
        delay(300)
        runCatching { focus.requestFocus() }
    }
    BasicTextField(
        value = code,
        // Digits only, so a pasted "123 456" or an autofilled code still fits.
        onValueChange = { onCode(it.filter { ch -> ch in '0'..'9' }.take(NAS_CODE_LENGTH)) },
        enabled = enabled,
        singleLine = true,
        // The digits are drawn in the boxes; the field itself stays invisible.
        textStyle = TextStyle(color = Color.Transparent),
        cursorBrush = SolidColor(Color.Transparent),
        keyboardOptions = NasKeyboards.code(),
        keyboardActions = KeyboardActions(onDone = { if (code.length == NAS_CODE_LENGTH) onSubmit() }),
        modifier = Modifier
            .widthIn(max = 380.dp)
            .fillMaxWidth()
            .focusRequester(focus)
            .onFocusChanged { focused = it.isFocused }
            .semantics {
                contentDescription = "$NAS_CODE_LENGTH-digit code"
                contentType = ContentType.SmsOtpCode
            },
        decorationBox = { inner ->
            Box {
                Box(Modifier.matchParentSize()) { inner() }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(NAS_CODE_LENGTH) { i ->
                        val active = focused && enabled && i == code.length.coerceAtMost(NAS_CODE_LENGTH - 1)
                        CodeBox(code.getOrNull(i), active, Modifier.weight(1f))
                    }
                }
            }
        },
    )
}

@Composable
private fun CodeBox(digit: Char?, active: Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    val border by animateColorAsState(if (active) Lime else SurfaceHigh, tween(160), label = "codeBox")
    Box(
        modifier
            .height(64.dp)
            .clip(shape)
            .background(SurfaceLow)
            .border(1.5.dp, border, shape)
            .clearAndSetSemantics {}, // the field itself reads out the code
        contentAlignment = Alignment.Center,
    ) {
        Text(digit?.toString().orEmpty(), style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
    }
}

/** The NAS screen after DSM accepted the login: a lime tick that pops in. */
@Composable
internal fun NasConnectedPage() {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val pop by animateFloatAsState(
        if (shown) 1f else 0.6f,
        spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
        label = "nasTick",
    )
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(112.dp).scale(pop).clip(CircleShape).background(Lime),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(Res.drawable.ic_check), contentDescription = null, tint = Ink, modifier = Modifier.size(56.dp))
        }
        Spacer(Modifier.height(28.dp))
        QuestionHeader("Connected to the *NAS*", "This phone is now trusted. From now on, your data has a copy on your NAS.")
    }
}
