package com.unh.fitnesstracker.ui.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.unh.fitnesstracker.MainActivity
import com.unh.fitnesstracker.R
import com.unh.fitnesstracker.data.model.Goal
import com.unh.fitnesstracker.data.model.Reminder

/** All notification channels used by goals, reminders, smart alerts, and outdoor tracking. */
class AppNotifier(context: Context) {

    private val app = context.applicationContext
    private val lastFired = mutableMapOf<String, Long>()

    init {
        val manager = app.getSystemService(NotificationManager::class.java)
        listOf(
            NotificationChannel(GOALS, "Goals", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "When you reach a goal target"
            },
            NotificationChannel(REMINDERS, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Scheduled workout reminders"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250, 200, 250)
                enableLights(true)
                lightColor = Color.GREEN
                if (Build.VERSION.SDK_INT >= 29) setAllowBubbles(true)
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
        val now = System.currentTimeMillis()
        synchronized(lastFired) {
            val previous = lastFired[reminder.id] ?: 0L
            if (now - previous < 45_000L) return
            lastFired[reminder.id] = now
        }
        val start = actionIntent(ReminderReceiver.ACTION_START, reminder)
        val snooze = actionIntent(ReminderReceiver.ACTION_SNOOZE, reminder)
        val notification = NotificationCompat.Builder(app, REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(reminderTitle(reminder))
            .setContentText("Start now or snooze 15 minutes")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Time to train. Start now or snooze 15 minutes."))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVibrate(longArrayOf(0, 250, 200, 250))
            .setLights(Color.GREEN, 600, 1_200)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp())
            .addAction(R.drawable.ic_stat_notify, "Start now", start)
            .addAction(0, "Snooze 15m", snooze)
            .build()
        notifySafe(Math.abs(reminder.id.hashCode()), notification)
    }

    fun smart(id: Int, title: String, text: String) {
        post(SMART, id, title, text)
    }

    fun outdoorOngoing(title: String, text: String): android.app.Notification =
        NotificationCompat.Builder(app, WORKOUT)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp())
            .build()

    private fun reminderTitle(reminder: Reminder): String {
        val name = reminder.templateName.ifBlank { reminder.label }
        return if (reminder.notifyMinutesBefore > 0) "Workout in ${reminder.notifyMinutesBefore} min: $name"
        else "Time for $name"
    }

    private fun post(channel: String, id: Int, title: String, text: String) {
        val notification = NotificationCompat.Builder(app, channel)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .build()
        notifySafe(id, notification)
    }

    private fun notifySafe(id: Int, notification: android.app.Notification) {
        runCatching { NotificationManagerCompat.from(app).notify(id, notification) }
            .onFailure { android.util.Log.w("AppNotifier", "notify failed", it) }
    }

    private fun openApp(): PendingIntent {
        val intent = Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(app, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun actionIntent(action: String, reminder: Reminder): PendingIntent {
        val intent = ReminderReceiver.intent(app, action, reminder)
        return PendingIntent.getBroadcast(
            app,
            (action + reminder.id).hashCode(),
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
