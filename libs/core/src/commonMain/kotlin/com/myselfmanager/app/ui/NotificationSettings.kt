package com.myselfmanager.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.ui.theme.TextSecondary

/**
 * The skeleton's notifications: what the system does to them. Each module's reminders and server
 * alerts are on its own settings page (the ⚙ on its page, or Settings → Modules).
 */
@Composable
fun NotificationSettings() {
    val access = rememberReminderAccess()
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ReminderNotices(access, late = "reminders and the end of rest")
        Text(
            "Each module's reminders and server alerts are in its settings: the ⚙ on its page, or Modules above.",
            color = TextSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
