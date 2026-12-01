package com.unh.fitnesstracker.ui.reminders

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unh.fitnesstracker.data.model.Reminder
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
    val context = LocalContext.current

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { viewModel.refreshPermissions() }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        viewModel.refreshPermissions()
    }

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
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Outlined.NotificationsOff, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                Text("Notifications are off", style = MaterialTheme.typography.titleMedium)
                            }
                            Text("Reminders cannot appear until you allow notifications.")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    if (Build.VERSION.SDK_INT >= 33) {
                                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        viewModel.openNotificationSettings()
                                    }
                                }) { Text("Allow") }
                                OutlinedButton(onClick = viewModel::openNotificationSettings) { Text("Settings") }
                            }
                        }
                    }
                }
            }
            if (!state.exactAlarmsAllowed) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Outlined.Schedule, contentDescription = null)
                                Text("Exact alarms are off", style = MaterialTheme.typography.titleMedium)
                            }
                            Text("Android may delay reminders. Allow exact alarms for on-time alerts.")
                            Button(onClick = viewModel::openExactAlarmSettings) { Text("Allow exact alarms") }
                        }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Try a notification", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Fires from this phone without waiting for the cloud.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(onClick = viewModel::testNow, modifier = Modifier.weight(1f)) { Text("Test now") }
                            OutlinedButton(onClick = viewModel::testInOneMinute, modifier = Modifier.weight(1f)) {
                                Text("Test in 1 min")
                            }
                        }
                    }
                }
            }
            if (state.reminders.isEmpty()) {
                item {
                    Text(
                        "No reminders yet. Tap + to add one, or try Test now.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Notifications,
                    contentDescription = null,
                    tint = if (reminder.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(end = 12.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        "%02d:%02d".format(reminder.hour, reminder.minute),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        reminder.templateName.ifBlank { reminder.label },
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (reminder.notifyMinutesBefore > 0) {
                        Text(
                            "Notify ${reminder.notifyMinutesBefore} min before",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(checked = reminder.enabled, onCheckedChange = onToggle)
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Delete") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                reminder.days.sorted().forEach { day ->
                    FilterChip(
                        selected = reminder.enabled,
                        onClick = onEdit,
                        label = {
                            Text(DayOfWeek.of(day).getDisplayName(TextStyle.SHORT, Locale.getDefault()))
                        },
                    )
                }
            }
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
