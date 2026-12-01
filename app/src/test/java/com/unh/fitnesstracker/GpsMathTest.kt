package com.unh.fitnesstracker

import com.unh.fitnesstracker.data.session.GpsMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsMathTest {

    @Test
    fun rejectsInaccurateFixes() {
        assertTrue(GpsMath.isAccurateEnough(0f))
        assertFalse(GpsMath.isAccurateEnough(250f))
        assertTrue(GpsMath.isAccurateEnough(12f))
    }

    @Test
    fun ignoresTinyAndHugeJumps() {
        assertFalse(GpsMath.shouldAccumulate(0.05))
        assertTrue(GpsMath.shouldAccumulate(0.2))
        assertFalse(GpsMath.shouldAccumulate(120.0))
        assertTrue(GpsMath.shouldAccumulate(8.0))
    }

    @Test
    fun standingStillIsNotADrawnRoute() {
        val pin = com.unh.fitnesstracker.data.model.RoutePoint(43.13, -70.92)
        assertFalse(GpsMath.hasDrawnRoute(listOf(pin, pin.copy(t = 1))))
        assertTrue(
            GpsMath.hasDrawnRoute(
                listOf(pin, pin.copy(lat = 43.14, lng = -70.91)),
            ),
        )
    }

    @Test
    fun rejectsNullIslandAndMissingFixes() {
        assertFalse(GpsMath.isValidLatLng(null, null))
        assertFalse(GpsMath.isValidLatLng(0.0, 0.0))
        assertTrue(GpsMath.isValidLatLng(43.13, -70.92))
    }

    @Test
    fun paceNeedsDistance() {
        assertEquals(0.0, GpsMath.paceSecPerKm(5.0, 60), 0.01)
        assertEquals(300.0, GpsMath.paceSecPerKm(1000.0, 300), 0.01)
        assertEquals("5:00", GpsMath.formatPace(300.0))
        assertEquals("--:--", GpsMath.formatPace(0.0))
    }
}
