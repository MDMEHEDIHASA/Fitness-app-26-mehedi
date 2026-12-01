package com.unh.fitnesstracker.ui.home

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unh.fitnesstracker.data.model.GoalPeriod
import com.unh.fitnesstracker.data.model.GoalStatus
import com.unh.fitnesstracker.data.model.GoalType
import com.unh.fitnesstracker.data.model.Reminder
import com.unh.fitnesstracker.data.model.Workout
import com.unh.fitnesstracker.data.progress.GoalCompletionTracker
import com.unh.fitnesstracker.data.progress.GoalProgressCalculator
import com.unh.fitnesstracker.data.repository.GoalRepository
import com.unh.fitnesstracker.data.repository.HealthRepository
import com.unh.fitnesstracker.data.repository.ReminderRepository
import com.unh.fitnesstracker.data.repository.UserRepository
import com.unh.fitnesstracker.data.repository.WatchRepository
import com.unh.fitnesstracker.data.repository.WorkoutRepository
import com.unh.fitnesstracker.data.session.ActiveWorkoutSession
import com.unh.fitnesstracker.data.session.OutdoorSession
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

data class HomeUiState(
    val firstName: String = "",
    val dateText: String = "",
    val watchConnected: Boolean = false,
    val steps: Int? = null,
    val stepGoal: Int = DEFAULT_STEP_GOAL,
    val heartRateBpm: Int? = null,
    val activeMinutes: Int = 0,
    val calories: Int = 0,
    val todaysPlan: TodaysPlan? = null,
    val workoutsThisWeek: Int = 0,
    val weeklyWorkoutGoal: Int? = null,
    val workoutInProgress: WorkoutInProgress? = null,
) {
    companion object {
        const val DEFAULT_STEP_GOAL = 10_000
    }
}

data class TodaysPlan(val name: String, val timeText: String, val templateId: String = "")

data class WorkoutInProgress(val name: String, val elapsedSec: Long, val outdoor: Boolean = false)

class HomeViewModel(
    uid: String,
    userRepository: UserRepository,
    workoutRepository: WorkoutRepository,
    goalRepository: GoalRepository,
    reminderRepository: ReminderRepository,
    healthRepository: HealthRepository,
    watchRepository: WatchRepository,
    session: ActiveWorkoutSession,
    outdoorSession: OutdoorSession,
    completionTracker: GoalCompletionTracker,
) : ViewModel() {

    private val dateFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d")
    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.now()
    private val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
    private val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        .atStartOfDay(zone).toInstant().toEpochMilli()
    private val monthStart = today.withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()

    private val thisMonth = workoutRepository.observeSince(uid, monthStart)
        .onStart { emit(emptyList()) }
        .catch { e ->
            Log.w(TAG, "Workout listener failed", e)
            emit(emptyList())
        }

    private val goals = goalRepository.observeGoals(uid)
        .onStart { emit(emptyList()) }
        .catch { e ->
            Log.w(TAG, "Goals listener failed", e)
            emit(emptyList())
        }

    private val reminders = reminderRepository.observeReminders(uid)
        .onStart { emit(emptyList()) }
        .catch { emit(emptyList()) }

    val uiState: StateFlow<HomeUiState> =
        combine(
            combine(
                userRepository.observeProfile(uid).catch { e ->
                    Log.w(TAG, "Profile listener failed", e)
                    emit(null)
                },
                thisMonth,
                session.state,
                outdoorSession.state,
            ) { profile, workouts, active, outdoor -> Quad(profile, workouts, active, outdoor) },
            combine(goals, reminders, healthRepository.snapshot, watchRepository.status) { g, r, h, w -> Quad(g, r, h, w) },
        ) { left, right ->
            val (profile, workouts, active, outdoor) = left
            val (allGoals, allReminders, health, watch) = right
            allGoals.filter { it.status == GoalStatus.ACTIVE }.forEach { goal ->
                completionTracker.check(
                    uid,
                    goal,
                    GoalProgressCalculator.progress(
                        goal,
                        workouts,
                        profile?.weightKg,
                        steps = health.steps,
                        restingHr = health.restingHr,
                    ),
                )
            }
            val week = workouts.filter { it.startedAt >= weekStart }
            val todays = workouts.filter { it.startedAt >= todayStart }
            val weeklyGoal = allGoals.firstOrNull {
                it.status == GoalStatus.ACTIVE && it.type == GoalType.WORKOUTS && it.period == GoalPeriod.WEEKLY
            }?.target?.toInt()
            val stepGoal = allGoals.firstOrNull {
                it.status == GoalStatus.ACTIVE && it.type == GoalType.STEPS && it.period == GoalPeriod.DAILY
            }?.target?.toInt()
            val heartRate = watch.heartRateBpm ?: health.heartRateBpm
            HomeUiState(
                firstName = profile?.firstName.orEmpty(),
                dateText = today.format(dateFormatter),
                watchConnected = watch.connected,
                steps = health.steps ?: watch.steps,
                stepGoal = stepGoal ?: HomeUiState.DEFAULT_STEP_GOAL,
                heartRateBpm = heartRate,
                activeMinutes = todays.sumOf(Workout::durationMinutes),
                calories = todays.sumOf(Workout::calories),
                todaysPlan = todaysPlan(allReminders),
                workoutsThisWeek = week.size,
                weeklyWorkoutGoal = weeklyGoal,
                workoutInProgress = when {
                    active != null -> WorkoutInProgress(active.name, active.elapsedSec, outdoor = false)
                    outdoor != null -> WorkoutInProgress(outdoor.name, outdoor.elapsedSec, outdoor = true)
                    else -> null
                },
            )
        }
            .catch { emit(HomeUiState(dateText = today.format(dateFormatter))) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = HomeUiState(dateText = today.format(dateFormatter)),
            )

    private fun todaysPlan(reminders: List<Reminder>): TodaysPlan? {
        val iso = today.dayOfWeek.value
        val match = reminders
            .filter { it.enabled && iso in it.days }
            .minByOrNull { it.hour * 60 + it.minute } ?: return null
        val time = LocalTime.of(match.hour.coerceIn(0, 23), match.minute.coerceIn(0, 59))
            .format(DateTimeFormatter.ofPattern("h:mm a"))
        return TodaysPlan(
            name = match.templateName.ifBlank { match.label },
            timeText = time,
            templateId = match.templateId,
        )
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    private companion object {
        const val TAG = "HomeViewModel"
    }
}
