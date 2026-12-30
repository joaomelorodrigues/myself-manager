package com.myselfmanager.app.workout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.myselfmanager.app.notify.ReminderPrefs
import com.myselfmanager.app.notify.ReminderScheduler
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.ui.NoticeGroup
import com.myselfmanager.app.ui.NoticeRow
import com.myselfmanager.app.ui.ReminderNotices
import com.myselfmanager.app.ui.TimeDialog
import com.myselfmanager.app.ui.clock
import com.myselfmanager.app.ui.rememberReminderAccess

/** Workout's settings: its reminders (training day, next workout, end of rest) and its place on the Myself Manager Server. */
@Composable
fun WorkoutSettings() {
    val context = LocalPlatformContext.current
    val access = rememberReminderAccess()
    /** Which reminder's time is being picked: "train" or "morning". */
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var training by rememberSaveable { mutableStateOf(ReminderPrefs.trainingEnabled(context)) }
    var trainHour by rememberSaveable { mutableStateOf(ReminderPrefs.trainingHour(context)) }
    var trainMinute by rememberSaveable { mutableStateOf(ReminderPrefs.trainingMinute(context)) }
    var morning by rememberSaveable { mutableStateOf(ReminderPrefs.morningEnabled(context)) }
    var morningHour by rememberSaveable { mutableStateOf(ReminderPrefs.morningHour(context)) }
    var morningMinute by rememberSaveable { mutableStateOf(ReminderPrefs.morningMinute(context)) }
    var rest by rememberSaveable { mutableStateOf(ReminderPrefs.restEnabled(context)) }

    ReminderNotices(access, late = "reminders and the end of rest")
    NoticeGroup("Reminders") {
        NoticeRow(
            "Training day reminder",
            "${clock(trainHour, trainMinute)} · only on days with a session",
            training,
            { training = it; access.arm(it) { on -> ReminderPrefs.setTraining(context, on) } },
            if (training) { { picking = "train" } } else null,
        )
        NoticeRow(
            "Next workout",
            "${clock(morningHour, morningMinute)} · plan and session name",
            morning,
            { morning = it; access.arm(it) { on -> ReminderPrefs.setMorning(context, on) } },
            if (morning) { { picking = "morning" } } else null,
        )
        NoticeRow("End of rest", "When the timer reaches zero", rest, {
            rest = it
            access.arm(it) { on -> ReminderPrefs.setRest(context, on) }
            if (!it) WorkoutReminders.cancelRest(context)
        })
    }
    com.myselfmanager.app.server.ModuleServerSettings(WorkoutModule)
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
    }
}
