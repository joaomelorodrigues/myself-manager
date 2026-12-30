package com.myselfmanager.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.myselfmanager.app.notify.ReminderScheduler
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.canScheduleExactAlarms
import com.myselfmanager.app.platform.hasExactAlarmSetting
import com.myselfmanager.app.platform.isIos
import com.myselfmanager.app.platform.notificationsEnabled
import com.myselfmanager.app.platform.openExactAlarmSettings
import com.myselfmanager.app.platform.openNotificationSettings
import com.myselfmanager.app.platform.pad2
import com.myselfmanager.app.platform.rememberNotificationPermissionRequest
import com.myselfmanager.app.ui.theme.DismissDialog
import com.myselfmanager.app.ui.theme.ErrorSurface
import com.myselfmanager.app.ui.theme.Hairline
import com.myselfmanager.app.ui.theme.OnErrorSurface
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.Surface as CardSurface
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary

/*
 * The parts every settings page is made of (Settings and each module's own): a group with its
 * title, a row with a switch, a time picker, and what the system does to reminders.
 */

/**
 * Whether reminders can show on this phone (notifications allowed, exact timing), read again each
 * time the app comes back from the system's screens, and the one way a reminder is switched.
 */
@Stable
class ReminderAccess internal constructor(private val context: PlatformContext) {
    var allowed by mutableStateOf(notificationsEnabled(context))
        internal set
    var exact by mutableStateOf(canScheduleExactAlarms(context))
        internal set
    internal var ask: () -> Unit = {}

    /**
     * Saves a reminder's switch with [save], plans the alarms again and, when one is turned on
     * while notifications are not allowed, asks for them (Android 13+'s permission, iOS's
     * authorisation).
     */
    fun arm(enable: Boolean, save: (Boolean) -> Unit) {
        save(enable)
        ReminderScheduler.reschedule(context)
        if (enable && !notificationsEnabled(context)) ask()
    }
}

@Composable
fun rememberReminderAccess(): ReminderAccess {
    val context = LocalPlatformContext.current
    val access = remember(context) { ReminderAccess(context) }
    // Android can have the permission and still have the app's notifications switched off.
    access.ask = rememberNotificationPermissionRequest { granted ->
        access.allowed = granted && (isIos || notificationsEnabled(context))
    }
    LifecycleResumeEffect(access) {
        // Back from the system screens: pick up the new state and put the alarms on the exact clock.
        access.allowed = notificationsEnabled(context)
        val nowExact = canScheduleExactAlarms(context)
        if (nowExact && !access.exact) ReminderScheduler.reschedule(context)
        access.exact = nowExact
        onPauseOrDispose { }
    }
    return access
}

/**
 * What stops reminders from showing (notifications off, no exact timing), with the button that
 * fixes it. [late] names what arrives late without exact timing ("reminders and the end of rest").
 */
@Composable
fun ReminderNotices(access: ReminderAccess, late: String = "reminders") {
    val context = LocalPlatformContext.current
    if (!access.allowed) {
        val device = if (isIos) "The iPhone" else "Android"
        SystemNotice("$device has this app's notifications turned off. No reminders will show.", "Turn on") {
            openNotificationSettings(context)
        }
    } else if (!access.exact && hasExactAlarmSetting) {
        SystemNotice("Without exact timing, $late may arrive late.", "Allow") {
            openExactAlarmSettings(context)
        }
    }
}

/** A titled group of rows on a card. */
@Composable
fun NoticeGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Accent, style = MaterialTheme.typography.titleMedium)
        Surface(shape = RoundedCornerShape(24.dp), color = CardSurface, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), content = content)
        }
    }
}

/**
 * A switch with its title and a line under it, and a hairline below. [onAdjust] makes the text a
 * button (a reminder's time); [trailing] goes before the switch.
 */
@Composable
fun NoticeRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
    onAdjust: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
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
                Text(subtitle, color = if (onAdjust != null) Accent else TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            trailing?.invoke()
            Switch(checked, onChecked, modifier = Modifier.semantics { contentDescription = title })
        }
        HorizontalDivider(color = Hairline)
    }
}

/** 24-hour clock picker (replaces Android's `TimePickerDialog`, which iOS does not have). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(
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
            }) { Text("OK", color = Accent) }
        },
        dismiss = { TextButton(onClick = onDismiss) { Text("Cancel", color = TextPrimary) } },
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TimePicker(state = state)
        }
    }
}

fun clock(hour: Int, minute: Int) = "${pad2(hour)}:${pad2(minute)}"

/** A system setting that stops something from working, with the one button that fixes it. */
@Composable
fun SystemNotice(text: String, action: String, onAction: () -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = ErrorSurface, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text, color = OnErrorSurface, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            TextButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(action, color = Accent, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
