package com.unh.fitnesstracker.data.session

/** Filters noisy GPS samples before they are added to an outdoor route. */
object GpsMath {
    /** Emulators often report accuracy 0. Accept that, reject only huge uncertainty. */
    fun isAccurateEnough(accuracyM: Float): Boolean = accuracyM in 0f..100f

    fun shouldAccumulate(deltaM: Double): Boolean = deltaM in 0.5..80.0

    fun hasDrawnRoute(route: List<com.unh.fitnesstracker.data.model.RoutePoint>): Boolean {
        if (route.size < 2) return false
        val latSpan = route.maxOf { it.lat } - route.minOf { it.lat }
        val lngSpan = route.maxOf { it.lng } - route.minOf { it.lng }
        return latSpan > 0.00005 || lngSpan > 0.00005
    }

    fun paceSecPerKm(distanceM: Double, elapsedSec: Long): Double =
        if (distanceM >= 10) elapsedSec / (distanceM / 1000.0) else 0.0

    fun formatPace(secPerKm: Double): String {
        if (secPerKm <= 0) return "--:--"
        val total = secPerKm.toInt()
        return "%d:%02d".format(total / 60, total % 60)
    }
}
