package com.unh.fitnesstracker.data.model

/** One scheduled workout reminder at users/{uid}/reminders/{id}. Days are ISO 1=Mon … 7=Sun. */
data class Reminder(
    val id: String = "",
    val label: String = "Workout",
    val hour: Int = 7,
    val minute: Int = 0,
    val days: List<Int> = listOf(1, 2, 3, 4, 5, 6, 7),
    val templateId: String = "",
    val templateName: String = "",
    val notifyMinutesBefore: Int = 15,
    val vibrateWatch: Boolean = false,
    val enabled: Boolean = true,
)

/** Toggles at users/{uid}/smartAlerts. */
data class SmartAlerts(
    val stepNudgeEnabled: Boolean = true,
    val inactivityEnabled: Boolean = true,
    val weeklySummaryEnabled: Boolean = true,
)
