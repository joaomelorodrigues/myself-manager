package com.myself.app.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.myself.app.notify.ReminderPrefs
import com.myself.app.notify.ReminderScheduler
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.canScheduleExactAlarms
import com.myself.app.platform.hhmm
import com.myself.app.platform.hasExactAlarmSetting
import com.myself.app.platform.isIos
import com.myself.app.platform.notificationsEnabled
import com.myself.app.platform.openExactAlarmSettings
import com.myself.app.platform.openNotificationSettings
import com.myself.app.platform.pad2
import com.myself.app.platform.rememberNotificationPermissionRequest
import com.myself.app.ui.theme.DismissDialog
import com.myself.app.ui.theme.Hairline
import com.myself.app.ui.theme.Primary
import com.myself.app.ui.theme.Surface as CardSurface
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import androidx.compose.material3.MaterialTheme

/** [off]: reminders of modules that are off, left out here. */
@Composable
fun NotificationSettings(off: Set<String> = emptySet()) {
    val context = LocalPlatformContext.current
    var allowed by remember { mutableStateOf(notificationsEnabled(context)) }
    // Android can have the permission and still have the app's notifications switched off.
    val ask = rememberNotificationPermissionRequest { granted -> allowed = granted && (isIos || notificationsEnabled(context)) }
    fun arm(enable: Boolean, save: (Boolean) -> Unit) {
        save(enable)
        ReminderScheduler.reschedule(context)
        // Android 13+ asks for the runtime permission; iOS asks for authorization once.
        if (enable && !notificationsEnabled(context)) ask()
    }
    /** Which reminder's time is being picked: "train", "morning", "mind" or "wellbeing". */
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var training by rememberSaveable { mutableStateOf(ReminderPrefs.trainingEnabled(context)) }
    var trainHour by rememberSaveable { mutableStateOf(ReminderPrefs.trainingHour(context)) }
    var trainMinute by rememberSaveable { mutableStateOf(ReminderPrefs.trainingMinute(context)) }
    var morning by rememberSaveable { mutableStateOf(ReminderPrefs.morningEnabled(context)) }
    var morningHour by rememberSaveable { mutableStateOf(ReminderPrefs.morningHour(context)) }
    var morningMinute by rememberSaveable { mutableStateOf(ReminderPrefs.morningMinute(context)) }
    var rest by rememberSaveable { mutableStateOf(ReminderPrefs.restEnabled(context)) }
    var nas by rememberSaveable { mutableStateOf(ReminderPrefs.nasEnabled(context)) }
    var meal by rememberSaveable { mutableStateOf(ReminderPrefs.mealEnabled(context)) }
    var lead by rememberSaveable { mutableStateOf(ReminderPrefs.mealLead(context)) }
    var leadOpen by rememberSaveable { mutableStateOf(false) }
    var supper by rememberSaveable { mutableStateOf(ReminderPrefs.supperEnabled(context)) }
    var batch by rememberSaveable { mutableStateOf(ReminderPrefs.batchEnabled(context)) }
    var fastOpen by rememberSaveable { mutableStateOf(ReminderPrefs.fastOpenEnabled(context)) }
    var fastClose by rememberSaveable { mutableStateOf(ReminderPrefs.fastCloseEnabled(context)) }
    var summary by rememberSaveable { mutableStateOf(ReminderPrefs.fastSummaryEnabled(context)) }
    var bed by rememberSaveable { mutableStateOf(ReminderPrefs.bedtimeEnabled(context)) }
    var mind by rememberSaveable { mutableStateOf(ReminderPrefs.mindEnabled(context)) }
    var mindHour by rememberSaveable { mutableStateOf(ReminderPrefs.mindHour(context)) }
    var mindMinute by rememberSaveable { mutableStateOf(ReminderPrefs.mindMinute(context)) }
    var wellbeing by rememberSaveable { mutableStateOf(ReminderPrefs.wellbeingEnabled(context)) }
    var wellbeingHour by rememberSaveable { mutableStateOf(ReminderPrefs.wellbeingHour(context)) }
    var wellbeingMinute by rememberSaveable { mutableStateOf(ReminderPrefs.wellbeingMinute(context)) }

    var exact by remember { mutableStateOf(canScheduleExactAlarms(context)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        // Back from the system screens: pick up the new state and put the alarms on the exact clock.
        allowed = notificationsEnabled(context)
        val nowExact = canScheduleExactAlarms(context)
        if (nowExact && !exact) ReminderScheduler.reschedule(context)
        exact = nowExact
        onPauseOrDispose { }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Notifications", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        if (!allowed) {
            val device = if (isIos) "The iPhone" else "Android"
            SystemNotice("$device has this app's notifications turned off. No reminders will show.", "Turn on") {
                openNotificationSettings(context)
            }
        } else if (!exact && hasExactAlarmSetting) {
            SystemNotice("Without exact timing, reminders and the end of rest may arrive late.", "Allow") {
                openExactAlarmSettings(context)
            }
        }
        // A module that is off takes its reminders with it (Workout, Nutrition, Mind).
        val train = ReminderScheduler.ACTION_TRAIN !in off
        val next = ReminderScheduler.ACTION_MORNING !in off
        val restEnd = ReminderScheduler.ACTION_REST !in off
        if (train || next || restEnd) {
            NoticeGroup("Workout") {
                if (train) {
                    NoticeRow(
                        "Training day reminder",
                        "${clock(trainHour, trainMinute)} · only on days with a session",
                        training,
                        { training = it; arm(it, { on -> ReminderPrefs.setTraining(context, on) }) },
                        if (training) { { picking = "train" } } else null,
                    )
                }
                if (next) {
                    NoticeRow(
                        "Next workout",
                        "${clock(morningHour, morningMinute)} · plan and session name",
                        morning,
                        { morning = it; arm(it, { on -> ReminderPrefs.setMorning(context, on) }) },
                        if (morning) { { picking = "morning" } } else null,
                    )
                }
                if (restEnd) {
                    NoticeRow("End of rest", "When the timer reaches zero", rest, {
                        rest = it
                        arm(it) { on -> ReminderPrefs.setRest(context, on) }
                        if (!it) ReminderScheduler.cancelRest(context)
                    })
                }
            }
        }
        val meals = listOf(ReminderScheduler.ACTION_MEAL, ReminderScheduler.ACTION_SUPPER, ReminderScheduler.ACTION_BATCH).filterNot { it in off }
        if (meals.isNotEmpty()) {
            NoticeGroup("Nutrition") {
                if (ReminderScheduler.ACTION_MEAL in meals) {
                    NoticeRow(
                        "Next meal",
                        "$lead min before · skips meals you've already eaten",
                        meal,
                        { meal = it; arm(it, { on -> ReminderPrefs.setMeal(context, on) }) },
                        if (meal) { { leadOpen = true } } else null,
                    )
                }
                if (ReminderScheduler.ACTION_SUPPER in meals) {
                    NoticeRow("Supper / quark", "At ${com.myself.app.nutri.SUPPER_TIME.hhmm()}, if it still fits the window", supper, {
                        supper = it
                        arm(it) { on -> ReminderPrefs.setSupper(context, on) }
                    })
                }
                if (ReminderScheduler.ACTION_BATCH in meals) {
                    NoticeRow("Sunday prep", "Sunday at 10:00", batch, {
                        batch = it
                        arm(it) { on -> ReminderPrefs.setBatch(context, on) }
                    })
                }
            }
        }
        val fasts = listOf(ReminderScheduler.ACTION_FAST_OPEN, ReminderScheduler.ACTION_FAST_CLOSE, ReminderScheduler.ACTION_FAST_SUMMARY).filterNot { it in off }
        if (fasts.isNotEmpty()) {
            NoticeGroup("Fasting") {
                if (ReminderScheduler.ACTION_FAST_OPEN in fasts) {
                    NoticeRow("Window opening", "5 min before it starts", fastOpen, {
                        fastOpen = it
                        arm(it) { on -> ReminderPrefs.setFastOpen(context, on) }
                    })
                }
                if (ReminderScheduler.ACTION_FAST_CLOSE in fasts) {
                    NoticeRow("Window closing", "30 min before it closes", fastClose, {
                        fastClose = it
                        arm(it) { on -> ReminderPrefs.setFastClose(context, on) }
                    })
                }
                if (ReminderScheduler.ACTION_FAST_SUMMARY in fasts) {
                    NoticeRow("Tomorrow's summary", "At 21:30, if the next day has a fast", summary, {
                        summary = it
                        arm(it) { on -> ReminderPrefs.setFastSummary(context, on) }
                    })
                }
            }
        }
        if (ReminderScheduler.ACTION_MIND !in off || ReminderScheduler.ACTION_WELLBEING !in off) {
            NoticeGroup("Mind") {
                if (ReminderScheduler.ACTION_MIND !in off) {
                    NoticeRow(
                        "Mind session",
                        "${clock(mindHour, mindMinute)} · today's focus",
                        mind,
                        { mind = it; arm(it) { on -> ReminderPrefs.setMind(context, on) } },
                        if (mind) { { picking = "mind" } } else null,
                    )
                }
                if (ReminderScheduler.ACTION_WELLBEING !in off) {
                    NoticeRow(
                        "Evening wellbeing",
                        "${clock(wellbeingHour, wellbeingMinute)} · gratitude, not training",
                        wellbeing,
                        { wellbeing = it; arm(it) { on -> ReminderPrefs.setWellbeing(context, on) } },
                        if (wellbeing) { { picking = "wellbeing" } } else null,
                    )
                }
            }
        }
        NoticeGroup("Sleep / general") {
            NoticeRow("Bedtime", "At 23:00", bed, {
                bed = it
                arm(it) { on -> ReminderPrefs.setBedtime(context, on) }
            })
            NoticeRow("NAS alerts", "Workout sent and uploads that need you", nas, {
                nas = it
                arm(it) { on -> ReminderPrefs.setNas(context, on) }
            })
        }
    }
    if (leadOpen) {
        DismissDialog(onDismiss = { leadOpen = false }, title = "How early") {
            Column {
                listOf(5, 10, 15, 30).forEach { minutes ->
                    TextButton(onClick = {
                        lead = minutes
                        ReminderPrefs.setMealLead(context, minutes)
                        ReminderScheduler.reschedule(context)
                        leadOpen = false
                    }) { Text("$minutes min", color = TextPrimary) }
                }
            }
        }
    }
    when (picking) {
        "train" -> TimeDialog("Training day reminder", trainHour, trainMinute, onDismiss = { picking = null }) { h, m ->
            trainHour = h
            trainMinute = m
            ReminderPrefs.setTrainingTime(context, h, m)
            ReminderScheduler.reschedule(context)
        }
        "morning" -> TimeDialog("Next workout", morningHour, morningMinute, onDismiss = { picking = null }) { h, m ->
            morningHour = h
            morningMinute = m
            ReminderPrefs.setMorningTime(context, h, m)
            ReminderScheduler.reschedule(context)
        }
        "mind" -> TimeDialog("Mind session", mindHour, mindMinute, onDismiss = { picking = null }) { h, m ->
            mindHour = h
            mindMinute = m
            ReminderPrefs.setMindTime(context, h, m)
            ReminderScheduler.reschedule(context)
        }
        "wellbeing" -> TimeDialog("Evening wellbeing", wellbeingHour, wellbeingMinute, onDismiss = { picking = null }) { h, m ->
            wellbeingHour = h
            wellbeingMinute = m
            ReminderPrefs.setWellbeingTime(context, h, m)
            ReminderScheduler.reschedule(context)
        }
    }
}

/** 24-hour clock picker (replaces Android's `TimePickerDialog`, which iOS does not have). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(
    title: String,
    hour: Int,
    minute: Int,
    onDismiss: () -> Unit,
    onPick: (Int, Int) -> Unit,
) {
    val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)
    DismissDialog(
        onDismiss = onDismiss,
        title = title,
        confirm = {
            TextButton(onClick = {
                onPick(state.hour, state.minute)
                onDismiss()
            }) { Text("OK", color = Primary) }
        },
        dismiss = { TextButton(onClick = onDismiss) { Text("Cancel", color = TextPrimary) } },
    ) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TimePicker(state = state)
        }
    }
}

@Composable
private fun NoticeGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Primary, style = MaterialTheme.typography.titleMedium)
        Surface(shape = RoundedCornerShape(24.dp), color = CardSurface) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), content = { content() })
        }
    }
}

/** A switch with its title and a line under it, and a hairline below. */
@Composable
internal fun NoticeRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
    onAdjust: (() -> Unit)? = null,
) {
    Column {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .then(if (onAdjust != null) Modifier.clickable(onClickLabel = "Change the time", onClick = onAdjust) else Modifier),
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                Text(title, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, color = if (onAdjust != null) Primary else TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked, onChecked, modifier = Modifier.semantics { contentDescription = title })
        }
        HorizontalDivider(color = Hairline)
    }
}

private fun clock(hour: Int, minute: Int) = "${pad2(hour)}:${pad2(minute)}"

/** A system setting that stops reminders from working, with the one button that fixes it. */
@Composable
private fun SystemNotice(text: String, action: String, onAction: () -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = Color(0xFF3A2420), modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text, color = Color(0xFFFFD2C8), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            TextButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(action, color = Primary, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
