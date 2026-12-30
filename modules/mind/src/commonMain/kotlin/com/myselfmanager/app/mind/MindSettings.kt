package com.myselfmanager.app.mind

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.myselfmanager.app.notify.ReminderPrefs
import com.myselfmanager.app.notify.ReminderScheduler
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.server.ModuleServerSettings
import com.myselfmanager.app.ui.NoticeGroup
import com.myselfmanager.app.ui.NoticeRow
import com.myselfmanager.app.ui.ReminderNotices
import com.myselfmanager.app.ui.TimeDialog
import com.myselfmanager.app.ui.clock
import com.myselfmanager.app.ui.rememberReminderAccess

/** Mind's settings: its two reminders (the session and the evening wellbeing), each with its time, and its place on the Myself Manager Server. */
@Composable
fun MindSettings() {
    val context = LocalPlatformContext.current
    val access = rememberReminderAccess()
    /** Which reminder's time is being picked: "mind" or "wellbeing". */
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var mind by rememberSaveable { mutableStateOf(ReminderPrefs.mindEnabled(context)) }
    var mindHour by rememberSaveable { mutableStateOf(ReminderPrefs.mindHour(context)) }
    var mindMinute by rememberSaveable { mutableStateOf(ReminderPrefs.mindMinute(context)) }
    var wellbeing by rememberSaveable { mutableStateOf(ReminderPrefs.wellbeingEnabled(context)) }
    var wellbeingHour by rememberSaveable { mutableStateOf(ReminderPrefs.wellbeingHour(context)) }
    var wellbeingMinute by rememberSaveable { mutableStateOf(ReminderPrefs.wellbeingMinute(context)) }

    ReminderNotices(access)
    NoticeGroup("Reminders") {
        NoticeRow(
            "Mind session",
            "${clock(mindHour, mindMinute)} · today's focus",
            mind,
            { mind = it; access.arm(it) { on -> ReminderPrefs.setMind(context, on) } },
            if (mind) { { picking = "mind" } } else null,
        )
        NoticeRow(
            "Evening wellbeing",
            "${clock(wellbeingHour, wellbeingMinute)} · gratitude, not training",
            wellbeing,
            { wellbeing = it; access.arm(it) { on -> ReminderPrefs.setWellbeing(context, on) } },
            if (wellbeing) { { picking = "wellbeing" } } else null,
        )
    }
    ModuleServerSettings(MindModule)
    when (picking) {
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
