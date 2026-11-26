package com.unh.fitnesstracker.ui.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.unh.fitnesstracker.MainActivity
import com.unh.fitnesstracker.R
import com.unh.fitnesstracker.data.model.Goal
import com.unh.fitnesstracker.data.model.Reminder

/** All notification channels used by goals, reminders, smart alerts, and outdoor tracking. */
class AppNotifier(context: Context) {

    private val app = context.applicationContext

    init {
        val manager = app.getSystemService(NotificationManager::class.java)
        listOf(
            NotificationChannel(GOALS, "Goals", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "When you reach a goal target"
            },
            NotificationChannel(REMINDERS, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Scheduled workout reminders"
            },
            NotificationChannel(SMART, "Smart alerts", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Step nudge, inactivity, weekly summary"
            },
            NotificationChannel(WORKOUT, "Workout in progress", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Ongoing outdoor tracking"
            },
        ).forEach(manager::createNotificationChannel)
    }

    fun goalCompleted(goal: Goal) {
        post(
            GOALS,
            goal.id.hashCode(),
            "Goal reached",
            "${goal.type.label} · ${goal.period.label.lowercase()} target hit",
        )
    }

    fun reminder(reminder: Reminder) {
        val start = actionIntent(ReminderReceiver.ACTION_START, reminder.id)
        val snooze = actionIntent(ReminderReceiver.ACTION_SNOOZE, reminder.id)
        val notification = NotificationCompat.Builder(app, REMINDERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(reminderTitle(reminder))
            .setContentText("Start now or snooze 15 minutes")
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .addAction(0, "Start now", start)
            .addAction(0, "Snooze 15m", snooze)
            .build()
        notifySafe(reminder.id.hashCode(), notification)
    }

    fun smart(id: Int, title: String, text: String) {
        post(SMART, id, title, text)
    }

    fun outdoorOngoing(title: String, text: String): android.app.Notification =
        NotificationCompat.Builder(app, WORKOUT)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openApp())
            .build()

    private fun reminderTitle(reminder: Reminder): String {
        val name = reminder.templateName.ifBlank { reminder.label }
        return if (reminder.notifyMinutesBefore > 0) "Workout in ${reminder.notifyMinutesBefore} min: $name"
        else "Time for $name"
    }

    private fun post(channel: String, id: Int, title: String, text: String) {
        val notification = NotificationCompat.Builder(app, channel)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .build()
        notifySafe(id, notification)
    }

    private fun notifySafe(id: Int, notification: android.app.Notification) {
        runCatching { NotificationManagerCompat.from(app).notify(id, notification) }
    }

    private fun openApp(): PendingIntent {
        val intent = Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(app, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun actionIntent(action: String, reminderId: String): PendingIntent {
        val intent = Intent(app, ReminderReceiver::class.java).setAction(action).putExtra(ReminderReceiver.EXTRA_ID, reminderId)
        return PendingIntent.getBroadcast(
            app,
            (action + reminderId).hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    companion object {
        const val GOALS = "goals"
        const val REMINDERS = "reminders"
        const val SMART = "smart"
        const val WORKOUT = "workout"
    }
}

/** Keeps the old name so Sprint 6 call sites still compile. */
class GoalNotifier(context: Context) {
    private val notifier = AppNotifier(context)
    fun goalCompleted(goal: Goal) = notifier.goalCompleted(goal)
}
