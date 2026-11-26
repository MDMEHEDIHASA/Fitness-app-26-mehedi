package com.unh.fitnesstracker.ui.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.unh.fitnesstracker.FitnessApp
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return
        val app = context.applicationContext as? FitnessApp ?: return
        val uid = SessionStore.uid(context) ?: return
        val pending = goAsync()
        app.container.appScope.launch {
            runCatching {
                val reminders = app.container.reminderRepository.allReminders(uid)
                app.container.reminderScheduler.scheduleAll(reminders)
                SmartAlertWorker.enqueue(app)
            }
            pending.finish()
        }
    }
}
