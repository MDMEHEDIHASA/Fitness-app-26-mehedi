package com.unh.fitnesstracker.ui.notify

import android.content.Context

/** Last signed-in uid so BootReceiver and WorkManager can reload reminders after a reboot. */
object SessionStore {
    private const val PREFS = "fitness_session"
    private const val UID = "uid"

    fun saveUid(context: Context, uid: String?) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(UID, uid).apply()
    }

    fun uid(context: Context): String? =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(UID, null)
}
