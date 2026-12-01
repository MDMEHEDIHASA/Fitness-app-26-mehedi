package com.unh.fitnesstracker.ui.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.unh.fitnesstracker.FitnessApp
import com.unh.fitnesstracker.data.model.Reminder

/** Backup path if AlarmManager is delayed by battery restrictions. */
class ReminderNotifyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? FitnessApp ?: return Result.success()
        val reminder = Reminder(
            id = inputData.getString(ReminderReceiver.EXTRA_ID).orEmpty(),
            label = inputData.getString(ReminderReceiver.EXTRA_LABEL) ?: "Workout",
            templateId = inputData.getString(ReminderReceiver.EXTRA_TEMPLATE_ID).orEmpty(),
            templateName = inputData.getString(ReminderReceiver.EXTRA_TEMPLATE_NAME).orEmpty(),
            notifyMinutesBefore = inputData.getInt(ReminderReceiver.EXTRA_MINUTES, 0),
        )
        if (reminder.id.isEmpty()) return Result.success()
        app.container.appNotifier.reminder(reminder)
        return Result.success()
    }
}
