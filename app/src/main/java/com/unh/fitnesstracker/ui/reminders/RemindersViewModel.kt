package com.unh.fitnesstracker.ui.reminders

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unh.fitnesstracker.data.model.Reminder
import com.unh.fitnesstracker.data.model.SmartAlerts
import com.unh.fitnesstracker.data.model.WorkoutTemplate
import com.unh.fitnesstracker.data.repository.ReminderRepository
import com.unh.fitnesstracker.data.repository.TemplateRepository
import com.unh.fitnesstracker.ui.notify.ReminderScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDateTime

data class RemindersUiState(
    val reminders: List<Reminder> = emptyList(),
    val templates: List<WorkoutTemplate> = emptyList(),
    val smart: SmartAlerts = SmartAlerts(),
    val notificationsAllowed: Boolean = true,
    val exactAlarmsAllowed: Boolean = true,
)

class RemindersViewModel(
    private val uid: String,
    private val reminderRepository: ReminderRepository,
    templateRepository: TemplateRepository,
    private val scheduler: ReminderScheduler,
    appContext: Context,
) : ViewModel() {

    private val app = appContext.applicationContext
    private val _notifications = MutableStateFlow(true)
    private val _exact = MutableStateFlow(true)

    val uiState: StateFlow<RemindersUiState> = combine(
        reminderRepository.observeReminders(uid).catch { e -> Log.w(TAG, "Reminders failed", e); emit(emptyList()) }
            .onEach { scheduler.scheduleAll(it) },
        templateRepository.observeTemplates(uid).catch { emit(emptyList()) },
        reminderRepository.observeSmartAlerts(uid).catch { emit(SmartAlerts()) },
        _notifications,
        _exact,
    ) { reminders, templates, smart, notifications, exact ->
        RemindersUiState(reminders, templates, smart, notifications, exact)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RemindersUiState())

    init {
        refreshPermissions()
    }

    fun refreshPermissions() {
        _notifications.value = androidx.core.app.NotificationManagerCompat.from(app).areNotificationsEnabled()
        _exact.value = if (Build.VERSION.SDK_INT >= 31) {
            app.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        } else true
    }

    fun save(reminder: Reminder) {
        val saved = reminderRepository.save(uid, reminder)
        scheduler.schedule(saved)
    }

    fun setEnabled(reminder: Reminder, enabled: Boolean) {
        reminderRepository.setEnabled(uid, reminder.id, enabled)
        scheduler.schedule(reminder.copy(enabled = enabled))
    }

    fun delete(reminder: Reminder) {
        reminderRepository.delete(uid, reminder.id)
        scheduler.cancel(reminder.id)
    }

    fun setSmart(alerts: SmartAlerts) {
        reminderRepository.saveSmartAlerts(uid, alerts)
    }

    fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= 31) {
            runCatching {
                app.startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                        .setData(Uri.parse("package:${app.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    fun openNotificationSettings() {
        runCatching {
            app.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, app.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    /** Immediate notification from the in-memory reminder — does not wait on Firestore. */
    fun testNow() {
        scheduler.notifyNow(testReminder("test-now", "Test reminder"))
    }

    /** Schedules a 1-minute alarm from the in-memory reminder — does not wait on Firestore. */
    fun testInOneMinute() {
        scheduler.scheduleIn(testReminder("test-1min", "Test in 1 minute"), 60_000L)
    }

    private fun testReminder(id: String, label: String): Reminder {
        val now = LocalDateTime.now()
        return Reminder(
            id = id,
            label = label,
            hour = now.hour,
            minute = now.minute,
            days = listOf(now.dayOfWeek.value),
            notifyMinutesBefore = 0,
            enabled = true,
        )
    }

    private companion object {
        const val TAG = "RemindersViewModel"
    }
}
