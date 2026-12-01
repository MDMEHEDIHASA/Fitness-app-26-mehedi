package com.unh.fitnesstracker.ui.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.WorkManager
import com.unh.fitnesstracker.FitnessApp
import com.unh.fitnesstracker.MainActivity
import com.unh.fitnesstracker.data.model.Reminder
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminder = fromIntent(intent) ?: return
        val app = context.applicationContext as? FitnessApp ?: return
        val pending = goAsync()
        val snooze = intent.getBooleanExtra(EXTRA_SNOOZE, false)
        app.container.appScope.launch {
            runCatching {
                when (intent.action) {
                    ACTION_FIRE -> fire(app, reminder, snooze)
                    ACTION_START -> start(app, context, reminder)
                    ACTION_SNOOZE -> app.container.reminderScheduler.scheduleSnooze(reminder)
                }
            }
            pending.finish()
        }
    }

    private suspend fun fire(app: FitnessApp, packed: Reminder, snooze: Boolean) {
        val uid = SessionStore.uid(app)
        val stored = if (uid != null) {
            runCatching {
                app.container.reminderRepository.allReminders(uid).firstOrNull { it.id == packed.id }
            }.getOrNull()
        } else null
        if (stored != null && !stored.enabled) return
        val reminder = packed.copy(
            enabled = stored?.enabled ?: true,
            templateId = packed.templateId.ifBlank { stored?.templateId.orEmpty() },
            templateName = packed.templateName.ifBlank { stored?.templateName.orEmpty() },
            label = packed.label.ifBlank { stored?.label ?: "Workout" },
        )
        app.container.appNotifier.reminder(reminder)
        WorkManager.getInstance(app).cancelUniqueWork("reminder-${reminder.id}")
        if (!snooze && stored != null && stored.enabled) {
            app.container.reminderScheduler.schedule(stored)
        }
    }

    private fun start(app: FitnessApp, context: Context, reminder: Reminder) {
        app.container.pendingStartTemplateId.value = reminder.templateId
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_START_TEMPLATE, reminder.templateId)
        context.startActivity(open)
    }

    companion object {
        const val ACTION_FIRE = "com.unh.fitnesstracker.REMINDER_FIRE"
        const val ACTION_START = "com.unh.fitnesstracker.REMINDER_START"
        const val ACTION_SNOOZE = "com.unh.fitnesstracker.REMINDER_SNOOZE"
        const val EXTRA_ID = "reminder_id"
        const val EXTRA_LABEL = "reminder_label"
        const val EXTRA_TEMPLATE_ID = "template_id"
        const val EXTRA_TEMPLATE_NAME = "template_name"
        const val EXTRA_MINUTES = "minutes_before"
        const val EXTRA_SNOOZE = "snooze"

        fun intent(context: Context, action: String, reminder: Reminder): Intent =
            Intent(context, ReminderReceiver::class.java)
                .setAction(action)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                .putExtra(EXTRA_ID, reminder.id)
                .putExtra(EXTRA_LABEL, reminder.label)
                .putExtra(EXTRA_TEMPLATE_ID, reminder.templateId)
                .putExtra(EXTRA_TEMPLATE_NAME, reminder.templateName)
                .putExtra(EXTRA_MINUTES, reminder.notifyMinutesBefore)

        fun fromIntent(intent: Intent): Reminder? {
            val id = intent.getStringExtra(EXTRA_ID) ?: return null
            return Reminder(
                id = id,
                label = intent.getStringExtra(EXTRA_LABEL) ?: "Workout",
                templateId = intent.getStringExtra(EXTRA_TEMPLATE_ID).orEmpty(),
                templateName = intent.getStringExtra(EXTRA_TEMPLATE_NAME).orEmpty(),
                notifyMinutesBefore = intent.getIntExtra(EXTRA_MINUTES, 0),
            )
        }
    }
}
