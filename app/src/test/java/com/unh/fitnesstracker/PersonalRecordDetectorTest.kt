package com.unh.fitnesstracker

import com.unh.fitnesstracker.data.model.RecordType
import com.unh.fitnesstracker.data.model.Workout
import com.unh.fitnesstracker.data.model.WorkoutType
import com.unh.fitnesstracker.data.progress.PersonalRecordDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalRecordDetectorTest {

    @Test
    fun longestRunBeatsPrevious() {
        val previous = PersonalRecordDetector.detect(
            Workout(type = WorkoutType.RUN, distanceM = 3000.0, durationSec = 1200, endedAt = 1),
            emptyList(),
        )
        val next = PersonalRecordDetector.detect(
            Workout(id = "w2", type = WorkoutType.RUN, distanceM = 8000.0, durationSec = 2400, endedAt = 2),
            previous,
        )
        assertTrue(next.any { it.type == RecordType.LONGEST_RUN && it.value == 8000.0 })
    }

    @Test
    fun fastest5kIsLowerIsBetter() {
        val slow = PersonalRecordDetector.detect(
            Workout(type = WorkoutType.RUN, distanceM = 5000.0, durationSec = 1800, endedAt = 1),
            emptyList(),
        )
        val fast = PersonalRecordDetector.detect(
            Workout(id = "w2", type = WorkoutType.RUN, distanceM = 5000.0, durationSec = 1500, endedAt = 2),
            slow,
        )
        assertEquals(1500.0, fast.first { it.type == RecordType.FASTEST_5K }.value, 0.01)
        val slower = PersonalRecordDetector.detect(
            Workout(id = "w3", type = WorkoutType.RUN, distanceM = 5000.0, durationSec = 2000, endedAt = 3),
            fast,
        )
        assertTrue(slower.none { it.type == RecordType.FASTEST_5K })
    }
}
