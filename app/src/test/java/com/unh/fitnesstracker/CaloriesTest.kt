package com.unh.fitnesstracker

import com.unh.fitnesstracker.data.model.Calories
import com.unh.fitnesstracker.data.model.WorkoutType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CaloriesTest {

    @Test
    fun hourOfRunningMatchesMetFormula() {
        val kcal = Calories.estimate(Calories.RUN_MET, 70.0, 3600)
        assertEquals((9.8 * 70).toInt(), kcal)
    }

    @Test
    fun runMetIsHarderThanWalk() {
        assertTrue(Calories.metFor(WorkoutType.RUN) > Calories.metFor(WorkoutType.WALK))
    }

    @Test
    fun zeroDurationIsZeroCalories() {
        assertEquals(0, Calories.estimate(Calories.STRENGTH_MET, 70.0, 0))
    }
}
