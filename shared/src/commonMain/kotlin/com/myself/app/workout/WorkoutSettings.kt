package com.myself.app.workout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.myself.app.modules.ModuleNasSettings
import com.myself.app.notify.ReminderPrefs
import com.myself.app.notify.ReminderScheduler
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.ui.NoticeGroup
import com.myself.app.ui.NoticeRow
import com.myself.app.ui.ReminderNotices
import com.myself.app.ui.TimeDialog
import com.myself.app.ui.clock
import com.myself.app.ui.rememberReminderAccess

/** Workout's settings: its reminders (training day, next workout, end of rest) and its copy on the NAS. */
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
            if (!it) ReminderScheduler.cancelRest(context)
        })
    }
    ModuleNasSettings(WorkoutModule)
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
