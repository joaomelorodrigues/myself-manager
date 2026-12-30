package com.myselfmanager.app.ui.theme

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.platform.epochDayToDate
import com.myselfmanager.app.platform.toEpochDay
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_event
import com.myselfmanager.app.ui.shortDate
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource
import com.myselfmanager.app.platform.isoDateOrNull

private const val DAY_MILLIS = 86_400_000L

/** The Material picker works in UTC-midnight millis, so the day number carries over unchanged. */
private fun LocalDate.pickerMillis(): Long = toEpochDay() * DAY_MILLIS

private fun pickerDate(millis: Long): LocalDate = epochDayToDate(millis.floorDiv(DAY_MILLIS))

/**
 * Calendar dialog with our own button labels.
 *
 * @param shownMonth month to open on when nothing is chosen yet (a birth date starts decades back).
 * @param latest last day that can be chosen, e.g. today for a birth date.
 * @param onClear when set, a "Clear" button removes the date.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(
    initial: LocalDate?,
    title: String,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    shownMonth: LocalDate? = null,
    latest: LocalDate? = null,
    onClear: (() -> Unit)? = null,
) {
    val selectable = remember(latest) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                latest == null || pickerDate(utcTimeMillis) <= latest

            override fun isSelectableYear(year: Int): Boolean = latest == null || year <= latest.year
        }
    }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial?.pickerMillis(),
        initialDisplayedMonthMillis = (initial ?: shownMonth)?.pickerMillis(),
        yearRange = DatePickerDefaults.YearRange.first..(latest?.year ?: DatePickerDefaults.YearRange.last),
        selectableDates = selectable,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = {
                    state.selectedDateMillis?.let { onPick(pickerDate(it)) }
                    onDismiss()
                },
            ) { Text("OK") }
        },
        dismissButton = {
            Row {
                if (onClear != null) {
                    TextButton(onClick = {
                        onClear()
                        onDismiss()
                    }) { Text("Clear") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    ) {
        DatePicker(
            state = state,
            title = { Text(title, Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp)) },
        )
    }
}

/**
 * Read-only field that opens [DateDialog]. The value stays an ISO date (`1990-01-31`),
 * shown as "31 Jan 1990". Text that isn't a valid date (from older versions) is shown
 * as it is until a day is picked.
 */
@Composable
fun DateField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    shownMonth: LocalDate? = null,
    latest: LocalDate? = null,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val date = remember(value) { isoDateOrNull(value.trim()) }
    Box(modifier) {
        OutlinedTextField(
            value = date?.let { shortDate(it) } ?: value,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { Icon(painterResource(Res.drawable.ic_event), contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
        )
        // Covers the field so a tap opens the calendar instead of focusing it (no keyboard).
        Box(
            Modifier
                .matchParentSize()
                .clickable(role = Role.Button, onClickLabel = "Choose $label") { open = true },
        )
    }
    if (open) {
        DateDialog(
            initial = date,
            title = label,
            onPick = { onValueChange(it.toString()) },
            onDismiss = { open = false },
            shownMonth = shownMonth,
            latest = latest,
            onClear = if (value.isNotBlank()) ({ onValueChange("") }) else null,
        )
    }
}
