package com.unh.fitnesstracker.ui.reminders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.unh.fitnesstracker.data.model.Reminder
import com.unh.fitnesstracker.data.model.WorkoutTemplate
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ReminderEditorDialog(
    initial: Reminder?,
    templates: List<WorkoutTemplate>,
    onSave: (Reminder) -> Unit,
    onDismiss: () -> Unit,
) {
    val time = rememberTimePickerState(
        initialHour = initial?.hour ?: 7,
        initialMinute = initial?.minute ?: 0,
        is24Hour = false,
    )
    var label by remember { mutableStateOf(initial?.label ?: "Workout") }
    var days by remember { mutableStateOf(initial?.days?.toSet() ?: (1..7).toSet()) }
    var templateId by remember { mutableStateOf(initial?.templateId.orEmpty()) }
    var minutesBefore by remember { mutableStateOf((initial?.notifyMinutesBefore ?: 15).toString()) }
    var vibrateWatch by remember { mutableStateOf(initial?.vibrateWatch ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New reminder" else "Edit reminder") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TimeInput(state = time)
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Label") }, singleLine = true)
                Text("Repeat")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..7).forEach { day ->
                        FilterChip(
                            selected = day in days,
                            onClick = { days = if (day in days) days - day else days + day },
                            label = {
                                Text(DayOfWeek.of(day).getDisplayName(TextStyle.NARROW, Locale.getDefault()))
                            },
                        )
                    }
                }
                Text("Template")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = templateId.isEmpty(),
                        onClick = { templateId = "" },
                        label = { Text("None") },
                    )
                    templates.forEach { template ->
                        FilterChip(
                            selected = templateId == template.id,
                            onClick = {
                                templateId = template.id
                                if (label == "Workout") label = template.name
                            },
                            label = { Text(template.name) },
                        )
                    }
                }
                OutlinedTextField(
                    value = minutesBefore,
                    onValueChange = { minutesBefore = it.filter(Char::isDigit).take(3) },
                    label = { Text("Notify minutes before") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Also vibrate my watch", modifier = Modifier.weight(1f).padding(end = 8.dp))
                    Switch(checked = vibrateWatch, onCheckedChange = { vibrateWatch = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (days.isEmpty()) return@TextButton
                    val template = templates.firstOrNull { it.id == templateId }
                    onSave(
                        Reminder(
                            id = initial?.id.orEmpty(),
                            label = label.trim().ifEmpty { "Workout" },
                            hour = time.hour,
                            minute = time.minute,
                            days = days.sorted(),
                            templateId = templateId,
                            templateName = template?.name.orEmpty(),
                            notifyMinutesBefore = minutesBefore.toIntOrNull() ?: 15,
                            vibrateWatch = vibrateWatch,
                            enabled = initial?.enabled ?: true,
                        ),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
