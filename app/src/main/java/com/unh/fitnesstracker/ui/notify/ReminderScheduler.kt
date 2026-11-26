package com.unh.fitnesstracker.ui.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.unh.fitnesstracker.data.model.Reminder
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

class ReminderScheduler(context: Context) {

    private val app = context.applicationContext
    private val alarms = app.getSystemService(AlarmManager::class.java)

    fun schedule(reminder: Reminder) {
        cancel(reminder.id)
        if (!reminder.enabled) return
        val triggerAt = nextTriggerMillis(reminder) ?: return
        val intent = Intent(app, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_FIRE)
            .putExtra(ReminderReceiver.EXTRA_ID, reminder.id)
        val pending = PendingIntent.getBroadcast(
            app,
            reminder.id.hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= 31 && !alarms.canScheduleExactAlarms()) {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } else {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        }.onFailure { Log.w(TAG, "Could not schedule reminder", it) }
    }

    fun scheduleSnooze(reminderId: String) {
        val intent = Intent(app, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_FIRE)
            .putExtra(ReminderReceiver.EXTRA_ID, reminderId)
            .putExtra(ReminderReceiver.EXTRA_SNOOZE, true)
        val pending = PendingIntent.getBroadcast(
            app,
            (reminderId + "snooze").hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val at = System.currentTimeMillis() + 15 * 60 * 1000L
        runCatching {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }.onFailure { Log.w(TAG, "Could not snooze reminder", it) }
    }

    fun cancel(reminderId: String) {
        val intent = Intent(app, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_FIRE)
        val pending = PendingIntent.getBroadcast(
            app,
            reminderId.hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE,
        ) ?: return
        alarms.cancel(pending)
    }

    fun scheduleAll(reminders: List<Reminder>) {
        reminders.forEach(::schedule)
    }

    companion object {
        private const val TAG = "ReminderScheduler"

        fun nextTriggerMillis(reminder: Reminder, now: LocalDateTime = LocalDateTime.now()): Long? {
            if (reminder.days.isEmpty()) return null
            val fireTime = now.toLocalTime()
                .withHour(reminder.hour.coerceIn(0, 23))
                .withMinute(reminder.minute.coerceIn(0, 59))
                .withSecond(0)
                .withNano(0)
                .minusMinutes(reminder.notifyMinutesBefore.toLong().coerceAtLeast(0))
            val isoDays = reminder.days.map { DayOfWeek.of(it.coerceIn(1, 7)) }.toSet()
            var candidate = now.withHour(fireTime.hour).withMinute(fireTime.minute).withSecond(0).withNano(0)
            if (!candidate.isAfter(now)) candidate = candidate.plusDays(1)
            repeat(8) {
                if (candidate.dayOfWeek in isoDays) {
                    return candidate.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                }
                candidate = candidate.plusDays(1)
            }
            val next = isoDays.minByOrNull { it.value } ?: return null
            return now.with(TemporalAdjusters.next(next))
                .withHour(fireTime.hour).withMinute(fireTime.minute).withSecond(0).withNano(0)
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
    }
}
