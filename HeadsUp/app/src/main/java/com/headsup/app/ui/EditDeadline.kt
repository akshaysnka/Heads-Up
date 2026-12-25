package com.headsup.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.headsup.app.core.HOUR
import com.headsup.app.core.Item
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickTime(minutes: Int, onClose: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(minutes / 60, minutes % 60, android.text.format.DateFormat.is24HourFormat(LocalContext.current))
    AlertDialog(
        onDismissRequest = onClose,
        text = { TimePicker(state) },
        confirmButton = { TextButton({ onPick(state.hour * 60 + state.minute) }) { Text("OK") } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditDeadline(old: Item?, now: Long, onClose: () -> Unit, onSave: (String, String, Long) -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val start = Instant.ofEpochMilli(old?.dueAt ?: now).atZone(zone)
    var title by rememberSaveable { mutableStateOf(old?.title.orEmpty()) }
    var course by rememberSaveable { mutableStateOf(old?.course.orEmpty()) }
    var day by rememberSaveable { mutableLongStateOf(start.toLocalDate().plusDays(if (old == null) 1 else 0).toEpochDay()) }
    var minutes by rememberSaveable { mutableIntStateOf(if (old == null) 23 * 60 + 59 else start.hour * 60 + start.minute) }
    var picking by rememberSaveable { mutableStateOf("") }
    val due = LocalDate.ofEpochDay(day).atTime(LocalTime.of(minutes / 60, minutes % 60)).atZone(zone).toInstant().toEpochMilli()
    val past = due <= now

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).imePadding().navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (old == null) "Add deadline" else "Edit deadline", style = MaterialTheme.typography.headlineSmall)
            val words = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            OutlinedTextField(title, { title = it.take(200) }, Modifier.fillMaxWidth(), label = { Text("What's due") }, keyboardOptions = words, maxLines = 3)
            OutlinedTextField(course, { course = it.take(80) }, Modifier.fillMaxWidth(), label = { Text("Course (optional)") }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton({ picking = "date" }, Modifier.weight(1f)) { Text(Format.dayName(due, now)) }
                FilledTonalButton({ picking = "time" }, Modifier.weight(1f)) { Text(Format.time(context, due)) }
            }
            if (past) Text("That time has already passed.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            else if (due - now < 3 * HOUR) Text("This is very soon, so there may be no time left for a reminder.", style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.End)) {
                if (old != null) TextButton(onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClose) { Text("Cancel") }
                Button({ onSave(title.trim(), course.trim(), due) }, enabled = title.isNotBlank() && !past) { Text("Save") }
            }
        }
    }

    if (picking == "date") {
        // The picker works in UTC days, whatever the phone's time zone.
        val state = rememberDatePickerState(LocalDate.ofEpochDay(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { picking = "" },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let { day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }
                    picking = ""
                }) { Text("OK") }
            },
            dismissButton = { TextButton({ picking = "" }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
    if (picking == "time") PickTime(minutes, { picking = "" }) { minutes = it; picking = "" }
}
