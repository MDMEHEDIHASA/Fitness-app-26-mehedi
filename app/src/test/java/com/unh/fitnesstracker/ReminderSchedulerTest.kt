package com.unh.fitnesstracker

import com.unh.fitnesstracker.data.model.Reminder
import com.unh.fitnesstracker.ui.notify.ReminderScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderSchedulerTest {

    @Test
    fun emptyDaysHasNoTrigger() {
        val reminder = Reminder(hour = 7, minute = 0, days = emptyList(), notifyMinutesBefore = 0)
        assertNull(ReminderScheduler.nextTriggerMillis(reminder, LocalDateTime.of(2026, 11, 16, 6, 0)))
    }

    @Test
    fun sameDayLaterTimeFiresToday() {
        val now = LocalDateTime.of(2026, 11, 16, 6, 0) // Monday
        val reminder = Reminder(hour = 7, minute = 30, days = listOf(1), notifyMinutesBefore = 0)
        val trigger = ReminderScheduler.nextTriggerMillis(reminder, now)
        assertNotNull(trigger)
        val local = java.time.Instant.ofEpochMilli(trigger!!).atZone(ZoneId.systemDefault()).toLocalDateTime()
        assertEquals(7, local.hour)
        assertEquals(30, local.minute)
        assertEquals(16, local.dayOfMonth)
    }

    @Test
    fun pastTimeRollsToNextMatchingDay() {
        val now = LocalDateTime.of(2026, 11, 16, 8, 0) // Monday after 7:00
        val reminder = Reminder(hour = 7, minute = 0, days = listOf(1, 3), notifyMinutesBefore = 0)
        val trigger = ReminderScheduler.nextTriggerMillis(reminder, now)!!
        val local = java.time.Instant.ofEpochMilli(trigger).atZone(ZoneId.systemDefault()).toLocalDateTime()
        assertEquals(18, local.dayOfMonth) // Wednesday
        assertEquals(7, local.hour)
    }

    @Test
    fun notifyMinutesBeforeMovesTriggerEarlier() {
        val now = LocalDateTime.of(2026, 11, 16, 6, 0)
        val reminder = Reminder(hour = 7, minute = 0, days = listOf(1), notifyMinutesBefore = 15)
        val trigger = ReminderScheduler.nextTriggerMillis(reminder, now)!!
        val local = java.time.Instant.ofEpochMilli(trigger).atZone(ZoneId.systemDefault()).toLocalDateTime()
        assertEquals(6, local.hour)
        assertEquals(45, local.minute)
    }

    @Test
    fun triggerIsAlwaysInTheFuture() {
        val now = LocalDateTime.of(2026, 11, 16, 7, 0)
        val reminder = Reminder(hour = 7, minute = 0, days = listOf(1), notifyMinutesBefore = 0)
        val trigger = ReminderScheduler.nextTriggerMillis(reminder, now)!!
        assertTrue(trigger > now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
    }
}
