package com.unh.fitnesstracker.ui.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.unh.fitnesstracker.MainActivity
import com.unh.fitnesstracker.data.model.Reminder
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

class ReminderScheduler(context: Context) {

    private val app = context.applicationContext
    private val alarms = app.getSystemService(AlarmManager::class.java)

    fun schedule(reminder: Reminder) {
        cancel(reminder.id)
        if (!reminder.enabled) return
        val triggerAt = nextTriggerMillis(reminder) ?: return
        scheduleAt(triggerAt, reminder, snooze = false)
    }

    fun scheduleIn(reminder: Reminder, delayMs: Long) {
        scheduleAt(System.currentTimeMillis() + delayMs, reminder, snooze = delayMs < 20 * 60_000L)
    }

    fun scheduleSnooze(reminder: Reminder) {
        scheduleAt(
            System.currentTimeMillis() + 15 * 60 * 1000L,
            reminder.copy(notifyMinutesBefore = 0),
            snooze = true,
        )
    }

    fun notifyNow(reminder: Reminder) {
        app.sendBroadcast(ReminderReceiver.intent(app, ReminderReceiver.ACTION_FIRE, reminder))
    }

    fun cancel(reminderId: String) {
        val intent = ReminderReceiver.intent(app, ReminderReceiver.ACTION_FIRE, Reminder(id = reminderId))
        val pending = PendingIntent.getBroadcast(
            app,
            reminderId.hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        alarms.cancel(pending)
        pending.cancel()
        WorkManager.getInstance(app).cancelUniqueWork("reminder-$reminderId")
    }

    fun scheduleAll(reminders: List<Reminder>) {
        reminders.forEach(::schedule)
    }

    private fun scheduleAt(triggerAt: Long, reminder: Reminder, snooze: Boolean) {
        val fire = ReminderReceiver.intent(app, ReminderReceiver.ACTION_FIRE, reminder)
            .putExtra(ReminderReceiver.EXTRA_SNOOZE, snooze)
        val pending = PendingIntent.getBroadcast(
            app,
            reminder.id.hashCode(),
            fire,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val show = PendingIntent.getActivity(
            app,
            reminder.id.hashCode() + 17,
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val exactAllowed = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
        runCatching {
            val info = AlarmManager.AlarmClockInfo(triggerAt, show)
            alarms.setAlarmClock(info, pending)
        }.onFailure {
            Log.w(TAG, "setAlarmClock failed, falling back", it)
            runCatching {
                if (!exactAllowed) {
                    alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                } else {
                    alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                }
            }.onFailure { Log.w(TAG, "Could not schedule reminder", it) }
        }
        val delay = (triggerAt - System.currentTimeMillis()).coerceAtLeast(1_000L)
        val work = OneTimeWorkRequestBuilder<ReminderNotifyWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    ReminderReceiver.EXTRA_ID to reminder.id,
                    ReminderReceiver.EXTRA_LABEL to reminder.label,
                    ReminderReceiver.EXTRA_TEMPLATE_ID to reminder.templateId,
                    ReminderReceiver.EXTRA_TEMPLATE_NAME to reminder.templateName,
                    ReminderReceiver.EXTRA_MINUTES to reminder.notifyMinutesBefore,
                ),
            )
            .build()
        WorkManager.getInstance(app).enqueueUniqueWork(
            "reminder-${reminder.id}",
            ExistingWorkPolicy.REPLACE,
            work,
        )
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
