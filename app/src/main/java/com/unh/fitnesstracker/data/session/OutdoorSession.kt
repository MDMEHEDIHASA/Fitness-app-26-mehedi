package com.unh.fitnesstracker.data.session

import android.location.Location
import com.unh.fitnesstracker.data.model.Calories
import com.unh.fitnesstracker.data.model.RoutePoint
import com.unh.fitnesstracker.data.model.Split
import com.unh.fitnesstracker.data.model.Workout
import com.unh.fitnesstracker.data.model.WorkoutType
import com.unh.fitnesstracker.ui.navigation.OutdoorType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class OutdoorState(
    val type: WorkoutType,
    val name: String,
    val startedAt: Long,
    val elapsedSec: Long = 0,
    val paused: Boolean = false,
    val locked: Boolean = false,
    val gpsReady: Boolean = false,
    val lastAccuracyM: Float = 0f,
    val lastLat: Double? = null,
    val lastLng: Double? = null,
    val distanceM: Double = 0.0,
    val route: List<RoutePoint> = emptyList(),
    val splits: List<Split> = emptyList(),
    val steps: Int = 0,
    val avgHr: Int? = null,
    val bodyWeightKg: Double = Calories.DEFAULT_BODY_WEIGHT_KG,
    val lastSpeedMps: Float = 0f,
) {
    val paceSecPerKm: Double
        get() = if (distanceM >= 10) elapsedSec / (distanceM / 1000.0) else 0.0
    val speedKmh: Double
        get() = when {
            distanceM >= 5 && elapsedSec > 0 -> (distanceM / 1000.0) / (elapsedSec / 3600.0)
            distanceM >= 5 && lastSpeedMps > 0.3f -> lastSpeedMps * 3.6
            else -> 0.0
        }
    val calories: Int
        get() = Calories.estimate(Calories.metFor(type), bodyWeightKg, elapsedSec)
}

class OutdoorSession(private val scope: CoroutineScope) {

    private val _state = MutableStateFlow<OutdoorState?>(null)
    val state: StateFlow<OutdoorState?> = _state.asStateFlow()

    private val _lastSaved = MutableStateFlow<Workout?>(null)
    val lastSaved: StateFlow<Workout?> = _lastSaved.asStateFlow()

    private var accumulatedMs = 0L
    private var runningSinceMs: Long? = null
    private var ticker: Job? = null
    /** Last point that counted toward distance — tiny walking steps accumulate against this. */
    private var lastDistanceLocation: Location? = null
    private var recording = false
    private var nextSplitKm = 1
    private var stepBaseline: Int? = null

    val isActive: Boolean get() = _state.value != null

    fun prepare(type: OutdoorType, bodyWeightKg: Double?): OutdoorState {
        val workoutType = when (type) {
            OutdoorType.RUN -> WorkoutType.RUN
            OutdoorType.WALK -> WorkoutType.WALK
            OutdoorType.CYCLE -> WorkoutType.CYCLE
        }
        recording = false
        lastDistanceLocation = null
        val prepared = OutdoorState(
            type = workoutType,
            name = type.label,
            startedAt = System.currentTimeMillis(),
            bodyWeightKg = bodyWeightKg ?: Calories.DEFAULT_BODY_WEIGHT_KG,
        )
        _state.value = prepared
        return prepared
    }

    fun start() {
        val current = _state.value ?: return
        accumulatedMs = 0
        runningSinceMs = System.currentTimeMillis()
        nextSplitKm = 1
        stepBaseline = null
        recording = true
        var route = current.route
        if (route.isEmpty() && GpsMath.isValidLatLng(current.lastLat, current.lastLng)) {
            route = listOf(
                RoutePoint(current.lastLat!!, current.lastLng!!, System.currentTimeMillis(), current.lastAccuracyM),
            )
        }
        _state.value = current.copy(
            startedAt = System.currentTimeMillis(),
            paused = false,
            route = route,
        )
        startTicker()
    }

    fun pause() {
        val running = runningSinceMs ?: return
        accumulatedMs += System.currentTimeMillis() - running
        runningSinceMs = null
        _state.value = _state.value?.copy(paused = true, elapsedSec = accumulatedMs / 1000)
        ticker?.cancel()
    }

    fun resume() {
        if (runningSinceMs != null) return
        runningSinceMs = System.currentTimeMillis()
        _state.value = _state.value?.copy(paused = false)
        startTicker()
    }

    fun setLocked(locked: Boolean) {
        _state.value = _state.value?.copy(locked = locked)
    }

    fun onLocation(location: Location) {
        val current = _state.value ?: return
        val accuracy = location.accuracy
        val ready = GpsMath.isAccurateEnough(accuracy)
        var distance = current.distanceM
        var route = current.route
        var splits = current.splits
        val point = RoutePoint(location.latitude, location.longitude, location.time, accuracy)
        if (ready && lastDistanceLocation == null) lastDistanceLocation = location
        if (route.isEmpty() && GpsMath.isValidLatLng(location.latitude, location.longitude)) {
            route = listOf(point)
        }
        if (ready && recording && !current.paused) {
            lastDistanceLocation?.let { previous ->
                val delta = previous.distanceTo(location).toDouble()
                when {
                    GpsMath.shouldAccumulate(delta) -> {
                        distance += delta
                        lastDistanceLocation = location
                    }
                    delta > 80.0 -> lastDistanceLocation = location
                }
            }
            val last = route.lastOrNull()
            val moved = last == null || last.lat != location.latitude || last.lng != location.longitude
            if (moved) {
                route = if (route.size < 2_000) route + point else route.drop(route.size / 10) + point
            }
            val km = (distance / 1000.0).toInt()
            if (km >= nextSplitKm) {
                splits = splits + Split(nextSplitKm, current.elapsedSec)
                nextSplitKm = km + 1
            }
        }
        val speed = if (location.hasSpeed()) location.speed else current.lastSpeedMps
        _state.value = current.copy(
            gpsReady = ready || current.gpsReady,
            lastAccuracyM = accuracy,
            lastLat = location.latitude,
            lastLng = location.longitude,
            distanceM = distance,
            route = route,
            splits = splits,
            lastSpeedMps = speed,
        )
    }

    fun setSteps(steps: Int) {
        _state.value = _state.value?.copy(steps = steps)
    }

    fun setHeartRate(bpm: Int?) {
        if (bpm == null || bpm <= 0) return
        val current = _state.value ?: return
        val avg = current.avgHr?.let { (it + bpm) / 2 } ?: bpm
        _state.value = current.copy(avgHr = avg)
    }

    fun setDailySteps(daily: Int) {
        if (daily <= 0) return
        val start = stepBaseline ?: daily.also { stepBaseline = it }
        setSteps((daily - start).coerceAtLeast(0))
    }

    fun buildWorkout(rating: Int?, notes: String): Workout? {
        val current = _state.value ?: return null
        val ended = System.currentTimeMillis()
        return Workout(
            type = current.type,
            name = current.name,
            startedAt = current.startedAt,
            endedAt = ended,
            durationSec = current.elapsedSec,
            distanceM = current.distanceM,
            calories = current.calories,
            avgHr = current.avgHr,
            avgPaceSecPerKm = current.paceSecPerKm,
            route = current.route,
            splits = current.splits,
            steps = current.steps,
            rating = rating,
            notes = notes.trim(),
            source = "PHONE",
        )
    }

    fun complete(saved: Workout) {
        ticker?.cancel()
        _lastSaved.value = saved
        _state.value = null
        lastDistanceLocation = null
        recording = false
        stepBaseline = null
    }

    fun discard() {
        ticker?.cancel()
        _state.value = null
        lastDistanceLocation = null
        recording = false
        stepBaseline = null
    }

    fun clearLastSaved() {
        _lastSaved.value = null
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (true) {
                delay(250)
                val running = runningSinceMs ?: continue
                val elapsed = (accumulatedMs + System.currentTimeMillis() - running) / 1000
                _state.value = _state.value?.copy(elapsedSec = elapsed)
            }
        }
    }
}
