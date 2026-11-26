package com.unh.fitnesstracker.ui.reminders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unh.fitnesstracker.data.model.Reminder
import com.unh.fitnesstracker.data.model.SmartAlerts
import com.unh.fitnesstracker.ui.main.MainScreenScaffold
import com.unh.fitnesstracker.ui.main.TopBarNav
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun RemindersScreen(viewModel: RemindersViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<Reminder?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermissions()
        onPauseOrDispose { }
    }

    MainScreenScaffold(
        title = "Reminders",
        nav = TopBarNav.Back(onBack),
        floatingActionButton = {
            FloatingActionButton(onClick = { creating = true }) {
                Icon(Icons.Filled.Add, contentDescription = "New reminder")
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!state.notificationsAllowed) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Notifications are off", style = MaterialTheme.typography.titleMedium)
                            Text("Reminders cannot appear until you allow notifications in system settings.")
                        }
                    }
                }
            }
            if (!state.exactAlarmsAllowed) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Exact alarms are off", style = MaterialTheme.typography.titleMedium)
                            Text("Android may delay reminders. Allow exact alarms for on-time alerts.")
                            TextButton(onClick = viewModel::openExactAlarmSettings) { Text("Allow exact alarms") }
                        }
                    }
                }
            }
            if (state.reminders.isEmpty()) {
                item {
                    Text("No reminders yet. Add one, or tap Test in 2 min.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = viewModel::testInTwoMinutes) { Text("Test in 2 minutes") }
                }
            }
            items(state.reminders, key = { it.id }) { reminder ->
                ReminderCard(
                    reminder = reminder,
                    onToggle = { viewModel.setEnabled(reminder, it) },
                    onEdit = { editing = reminder },
                    onDelete = { viewModel.delete(reminder) },
                )
            }
            item { Text("Smart alerts", style = MaterialTheme.typography.titleMedium) }
            item {
                SmartRow("Step-goal nudge at 6 PM", state.smart.stepNudgeEnabled) {
                    viewModel.setSmart(state.smart.copy(stepNudgeEnabled = it))
                }
            }
            item {
                SmartRow("Inactivity alert", state.smart.inactivityEnabled) {
                    viewModel.setSmart(state.smart.copy(inactivityEnabled = it))
                }
            }
            item {
                SmartRow("Weekly summary (Sunday)", state.smart.weeklySummaryEnabled) {
                    viewModel.setSmart(state.smart.copy(weeklySummaryEnabled = it))
                }
            }
        }
    }

    if (creating || editing != null) {
        ReminderEditorDialog(
            initial = editing,
            templates = state.templates,
            onSave = {
                viewModel.save(it)
                creating = false
                editing = null
            },
            onDismiss = {
                creating = false
                editing = null
            },
        )
    }
}

@Composable
private fun ReminderCard(
    reminder: Reminder,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("%02d:%02d".format(reminder.hour, reminder.minute), style = MaterialTheme.typography.titleLarge)
                Text(reminder.templateName.ifBlank { reminder.label }, style = MaterialTheme.typography.titleSmall)
                Text(dayLabel(reminder.days), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = reminder.enabled, onCheckedChange = onToggle)
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Delete") }
        }
    }
}

@Composable
private fun SmartRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}

internal fun dayLabel(days: List<Int>): String {
    if (days.size >= 7) return "Every day"
    if (days.toSet() == setOf(1, 2, 3, 4, 5)) return "Weekdays"
    if (days.toSet() == setOf(6, 7)) return "Weekends"
    return days.sorted().joinToString(" ") {
        DayOfWeek.of(it).getDisplayName(TextStyle.SHORT, Locale.getDefault())
    }
}
