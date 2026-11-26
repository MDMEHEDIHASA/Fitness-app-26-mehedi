package com.unh.fitnesstracker.ui.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.unh.fitnesstracker.FitnessApp
import com.unh.fitnesstracker.MainActivity
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getStringExtra(EXTRA_ID) ?: return
        val app = context.applicationContext as? FitnessApp ?: return
        val uid = SessionStore.uid(context) ?: return
        val pending = goAsync()
        app.container.appScope.launch {
            runCatching {
                when (intent.action) {
                    ACTION_FIRE -> fire(app, uid, reminderId)
                    ACTION_START -> start(app, context, uid, reminderId)
                    ACTION_SNOOZE -> app.container.reminderScheduler.scheduleSnooze(reminderId)
                }
            }
            pending.finish()
        }
    }

    private suspend fun fire(app: FitnessApp, uid: String, reminderId: String) {
        val reminder = app.container.reminderRepository.allReminders(uid).firstOrNull { it.id == reminderId } ?: return
        if (!reminder.enabled) return
        app.container.appNotifier.reminder(reminder)
        app.container.reminderScheduler.schedule(reminder)
    }

    private suspend fun start(app: FitnessApp, context: Context, uid: String, reminderId: String) {
        val reminder = app.container.reminderRepository.allReminders(uid).firstOrNull { it.id == reminderId }
        app.container.pendingStartTemplateId.value = reminder?.templateId.orEmpty()
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_START_TEMPLATE, reminder?.templateId.orEmpty())
        context.startActivity(open)
    }

    companion object {
        const val ACTION_FIRE = "com.unh.fitnesstracker.REMINDER_FIRE"
        const val ACTION_START = "com.unh.fitnesstracker.REMINDER_START"
        const val ACTION_SNOOZE = "com.unh.fitnesstracker.REMINDER_SNOOZE"
        const val EXTRA_ID = "reminder_id"
        const val EXTRA_SNOOZE = "snooze"
    }
}
