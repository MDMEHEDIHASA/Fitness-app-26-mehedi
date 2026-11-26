package com.unh.fitnesstracker.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.unh.fitnesstracker.data.model.Reminder
import com.unh.fitnesstracker.data.model.SmartAlerts
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ReminderRepository(private val db: FirebaseFirestore) {

    private fun reminders(uid: String) =
        db.collection(UserRepository.USERS).document(uid).collection(REMINDERS)

    private fun smartDoc(uid: String) =
        db.collection(UserRepository.USERS).document(uid).collection(SETTINGS).document(SMART)

    fun observeReminders(uid: String): Flow<List<Reminder>> =
        reminders(uid)
            .orderBy("hour", Query.Direction.ASCENDING)
            .observe { snapshot ->
                snapshot.documents.mapNotNull { it.toData(Reminder::class.java)?.copy(id = it.id) }
                    .sortedWith(compareBy({ it.hour }, { it.minute }))
            }

    fun observeSmartAlerts(uid: String): Flow<SmartAlerts> =
        smartDoc(uid).observe { snapshot ->
            if (!snapshot.exists()) SmartAlerts()
            else snapshot.toData(SmartAlerts::class.java) ?: SmartAlerts()
        }.map { it ?: SmartAlerts() }

    fun save(uid: String, reminder: Reminder): Reminder {
        val doc = if (reminder.id.isEmpty()) reminders(uid).document() else reminders(uid).document(reminder.id)
        val saved = reminder.copy(id = doc.id)
        doc.set(saved).logFailure("save reminder")
        return saved
    }

    fun delete(uid: String, reminderId: String) {
        reminders(uid).document(reminderId).delete().logFailure("delete reminder")
    }

    fun setEnabled(uid: String, reminderId: String, enabled: Boolean) {
        reminders(uid).document(reminderId).set(mapOf("enabled" to enabled), SetOptions.merge())
            .logFailure("toggle reminder")
    }

    fun saveSmartAlerts(uid: String, alerts: SmartAlerts) {
        smartDoc(uid).set(alerts).logFailure("save smart alerts")
    }

    suspend fun allReminders(uid: String): List<Reminder> =
        reminders(uid).get().await().documents.mapNotNull { it.toData(Reminder::class.java)?.copy(id = it.id) }

    companion object {
        const val REMINDERS = "reminders"
        const val SETTINGS = "settings"
        const val SMART = "smartAlerts"
    }
}
