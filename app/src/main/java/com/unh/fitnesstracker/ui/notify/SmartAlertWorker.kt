package com.unh.fitnesstracker.ui.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.unh.fitnesstracker.FitnessApp
import com.unh.fitnesstracker.data.model.GoalPeriod
import com.unh.fitnesstracker.data.model.GoalStatus
import com.unh.fitnesstracker.data.model.GoalType
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

class SmartAlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? FitnessApp ?: return Result.success()
        val uid = SessionStore.uid(applicationContext) ?: return Result.success()
        val smart = runCatching { app.container.reminderRepository.observeSmartAlerts(uid).first() }
            .getOrDefault(com.unh.fitnesstracker.data.model.SmartAlerts())
        val now = LocalTime.now()
        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()
        val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            .atStartOfDay(zone).toInstant().toEpochMilli()

        val workouts = runCatching { app.container.workoutRepository.observeSince(uid, weekStart).first() }
            .getOrDefault(emptyList())
        val steps = app.container.healthRepository.stepsToday()
        val goals = runCatching { app.container.goalRepository.observeGoals(uid).first() }.getOrDefault(emptyList())
        val stepGoal = goals.firstOrNull {
            it.status == GoalStatus.ACTIVE && it.type == GoalType.STEPS && it.period == GoalPeriod.DAILY
        }?.target?.toInt() ?: 10_000

        if (smart.stepNudgeEnabled && now.hour >= 18 && (steps ?: 0) < stepGoal) {
            app.container.appNotifier.smart(
                1801,
                "Step nudge",
                "You are at ${steps ?: 0} of $stepGoal steps. A short walk still counts.",
            )
        }
        if (smart.inactivityEnabled && workouts.none { it.startedAt >= todayStart } && now.hour >= 17) {
            app.container.appNotifier.smart(1802, "Still time to train", "No workout logged today yet.")
        }
        if (smart.weeklySummaryEnabled && today.dayOfWeek == DayOfWeek.SUNDAY && now.hour >= 18) {
            val week = workouts.filter { it.startedAt >= weekStart }
            app.container.appNotifier.smart(
                1803,
                "Weekly summary",
                "${week.size} workouts · ${week.sumOf { it.durationMinutes }} active min this week.",
            )
        }
        return Result.success()
    }

    companion object {
        fun enqueue(context: Context) {
            val request = PeriodicWorkRequestBuilder<SmartAlertWorker>(6, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "smart-alerts",
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
