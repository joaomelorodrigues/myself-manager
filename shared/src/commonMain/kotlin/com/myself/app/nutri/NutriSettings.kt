package com.myself.app.nutri

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.myself.app.modules.ModuleNasSettings
import com.myself.app.notify.ReminderPrefs
import com.myself.app.notify.ReminderScheduler
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.hhmm
import com.myself.app.ui.NoticeGroup
import com.myself.app.ui.NoticeRow
import com.myself.app.ui.ReminderNotices
import com.myself.app.ui.rememberReminderAccess
import com.myself.app.ui.theme.DismissDialog
import com.myself.app.ui.theme.TextPrimary

/** Nutrition's settings: its meal reminders, the fasting window's and its copy on the NAS. */
@Composable
fun NutriSettings() {
    val context = LocalPlatformContext.current
    val access = rememberReminderAccess()
    var meal by rememberSaveable { mutableStateOf(ReminderPrefs.mealEnabled(context)) }
    var lead by rememberSaveable { mutableStateOf(ReminderPrefs.mealLead(context)) }
    var leadOpen by rememberSaveable { mutableStateOf(false) }
    var supper by rememberSaveable { mutableStateOf(ReminderPrefs.supperEnabled(context)) }
    var batch by rememberSaveable { mutableStateOf(ReminderPrefs.batchEnabled(context)) }
    var fastOpen by rememberSaveable { mutableStateOf(ReminderPrefs.fastOpenEnabled(context)) }
    var fastClose by rememberSaveable { mutableStateOf(ReminderPrefs.fastCloseEnabled(context)) }
    var summary by rememberSaveable { mutableStateOf(ReminderPrefs.fastSummaryEnabled(context)) }

    ReminderNotices(access)
    NoticeGroup("Meals") {
        NoticeRow(
            "Next meal",
            "$lead min before · skips meals you've already eaten",
            meal,
            { meal = it; access.arm(it) { on -> ReminderPrefs.setMeal(context, on) } },
            if (meal) { { leadOpen = true } } else null,
        )
        NoticeRow("Supper / quark", "At ${SUPPER_TIME.hhmm()}, if it still fits the window", supper, {
            supper = it
            access.arm(it) { on -> ReminderPrefs.setSupper(context, on) }
        })
        NoticeRow("Sunday prep", "Sunday at 10:00", batch, {
            batch = it
            access.arm(it) { on -> ReminderPrefs.setBatch(context, on) }
        })
    }
    NoticeGroup("Fasting") {
        NoticeRow("Window opening", "5 min before it starts", fastOpen, {
            fastOpen = it
            access.arm(it) { on -> ReminderPrefs.setFastOpen(context, on) }
        })
        NoticeRow("Window closing", "30 min before it closes", fastClose, {
            fastClose = it
            access.arm(it) { on -> ReminderPrefs.setFastClose(context, on) }
        })
        NoticeRow("Tomorrow's summary", "At 21:30, if the next day has a fast", summary, {
            summary = it
            access.arm(it) { on -> ReminderPrefs.setFastSummary(context, on) }
        })
    }
    ModuleNasSettings(NutriModule)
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
}
