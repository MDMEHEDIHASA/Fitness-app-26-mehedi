package com.unh.fitnesstracker

import com.unh.fitnesstracker.data.model.Goal
import com.unh.fitnesstracker.data.model.GoalPeriod
import com.unh.fitnesstracker.data.model.GoalType
import com.unh.fitnesstracker.data.model.Workout
import com.unh.fitnesstracker.data.progress.GoalProgressCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class GoalProgressCalculatorTest {

    private val today = LocalDate.of(2026, 11, 18)
    private val zone = ZoneOffset.UTC

    @Test
    fun weeklyWorkoutsReachTarget() {
        val start = GoalProgressCalculator.periodStart(GoalPeriod.WEEKLY, today, zone)
        val workouts = List(4) { Workout(startedAt = start + it * 1000L, durationSec = 60) }
        val goal = Goal(type = GoalType.WORKOUTS, period = GoalPeriod.WEEKLY, target = 4.0)
        val progress = GoalProgressCalculator.progress(goal, workouts, null, zone = zone, today = today)
        assertEquals(4.0, progress.current, 0.01)
        assertTrue(progress.reached)
    }

    @Test
    fun stepGoalUsesSensorCount() {
        val goal = Goal(type = GoalType.STEPS, period = GoalPeriod.DAILY, target = 10_000.0)
        val short = GoalProgressCalculator.progress(goal, emptyList(), null, steps = 2_000, zone = zone, today = today)
        assertFalse(short.reached)
        val done = GoalProgressCalculator.progress(goal, emptyList(), null, steps = 10_000, zone = zone, today = today)
        assertTrue(done.reached)
    }
}
