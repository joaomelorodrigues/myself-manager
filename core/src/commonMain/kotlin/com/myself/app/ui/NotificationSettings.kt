package com.myself.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.myself.app.notify.ReminderPrefs
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.ui.theme.TextSecondary

/**
 * The skeleton's notifications: what the system does to them, and the NAS alerts. Each module's
 * reminders are on its own settings page (the ⚙ on its page, or Settings → Modules).
 */
@Composable
fun NotificationSettings() {
    val context = LocalPlatformContext.current
    val access = rememberReminderAccess()
    var nas by rememberSaveable { mutableStateOf(ReminderPrefs.nasEnabled(context)) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ReminderNotices(access, late = "reminders and the end of rest")
        NoticeGroup("NAS") {
            NoticeRow("NAS alerts", "Workout sent and uploads that need you", nas, {
                nas = it
                access.arm(it) { on -> ReminderPrefs.setNas(context, on) }
            })
        }
        Text(
            "Each module's reminders are in its settings: the ⚙ on its page, or Modules above.",
            color = TextSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
