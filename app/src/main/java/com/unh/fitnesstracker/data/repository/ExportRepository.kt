package com.unh.fitnesstracker.data.repository

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.unh.fitnesstracker.data.model.UserProfile
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets

class ExportRepository(
    private val db: FirebaseFirestore,
    private val userRepository: UserRepository,
) {

    suspend fun exportJson(context: Context, uid: String): Uri {
        val root = JSONObject()
        root.put("exportedAt", System.currentTimeMillis())
        root.put("profile", userRepository.getProfile(uid)?.toJson() ?: JSONObject())
        root.put("workouts", collection(uid, WorkoutRepository.WORKOUTS).toJsonArray())
        root.put("templates", collection(uid, "templates").toJsonArray())
        root.put("customExercises", collection(uid, "customExercises").toJsonArray())
        root.put("personalRecords", collection(uid, ProgressRepository.RECORDS).toJsonArray())
        root.put("bodyWeight", collection(uid, ProgressRepository.BODY_WEIGHT).toJsonArray())
        root.put("goals", collection(uid, "goals").toJsonArray())
        root.put("reminders", collection(uid, ReminderRepository.REMINDERS).toJsonArray())
        root.put("dailyStats", collection(uid, HealthRepository.DAILY).toJsonArray())

        val dir = File(context.cacheDir, "export").apply { mkdirs() }
        val file = File(dir, "fitness-tracker-export.json")
        file.writeText(root.toString(2), StandardCharsets.UTF_8)
        return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    suspend fun deleteAllUserData(uid: String) {
        listOf(
            WorkoutRepository.WORKOUTS,
            "templates",
            "customExercises",
            ProgressRepository.RECORDS,
            ProgressRepository.BODY_WEIGHT,
            "goals",
            ReminderRepository.REMINDERS,
            HealthRepository.DAILY,
            ReminderRepository.SETTINGS,
        ).forEach { name ->
            val col = db.collection(UserRepository.USERS).document(uid).collection(name)
            col.get().await().documents.forEach { it.reference.delete().await() }
        }
        db.collection(UserRepository.USERS).document(uid).delete().await()
    }

    private suspend fun collection(uid: String, name: String) =
        db.collection(UserRepository.USERS).document(uid).collection(name).get().await()

    private fun com.google.firebase.firestore.QuerySnapshot.toJsonArray(): JSONArray {
        val array = JSONArray()
        documents.forEach { doc ->
            val obj = JSONObject()
            obj.put("id", doc.id)
            doc.data?.forEach { (key, value) -> obj.put(key, jsonValue(value)) }
            array.put(obj)
        }
        return array
    }

    private fun jsonValue(value: Any?): Any = when (value) {
        null -> JSONObject.NULL
        is Number, is Boolean, is String -> value
        is Map<*, *> -> JSONObject(value.mapKeys { it.key.toString() }.mapValues { jsonValue(it.value) })
        is List<*> -> JSONArray(value.map { jsonValue(it) })
        else -> value.toString()
    }

    private fun UserProfile.toJson() = JSONObject()
        .put("uid", uid)
        .put("fullName", fullName)
        .put("email", email)
        .put("age", age)
        .put("heightCm", heightCm)
        .put("weightKg", weightKg)
}

private fun JSONObject.put(key: String, value: Int?) = apply { if (value != null) put(key, value) else put(key, JSONObject.NULL) }
private fun JSONObject.put(key: String, value: Double?) = apply { if (value != null) put(key, value) else put(key, JSONObject.NULL) }
