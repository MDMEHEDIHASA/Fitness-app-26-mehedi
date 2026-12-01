package com.unh.fitnesstracker.ui.outdoor

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unh.fitnesstracker.data.model.PersonalRecord
import com.unh.fitnesstracker.data.model.Workout
import com.unh.fitnesstracker.data.progress.PersonalRecordDetector
import com.unh.fitnesstracker.data.repository.HealthRepository
import com.unh.fitnesstracker.data.repository.ProgressRepository
import com.unh.fitnesstracker.data.repository.WatchRepository
import com.unh.fitnesstracker.data.repository.WorkoutRepository
import com.unh.fitnesstracker.data.session.OutdoorSession
import com.unh.fitnesstracker.data.session.OutdoorState
import com.unh.fitnesstracker.ui.navigation.OutdoorType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class OutdoorViewModel(
    private val appContext: Context,
    private val uid: String,
    type: OutdoorType,
    private val session: OutdoorSession,
    private val workoutRepository: WorkoutRepository,
    private val progressRepository: ProgressRepository,
    healthRepository: HealthRepository,
    watchRepository: WatchRepository,
    bodyWeightKg: Double?,
) : ViewModel() {

    val state: StateFlow<OutdoorState?> = session.state
    val lastSaved: StateFlow<Workout?> = session.lastSaved

    private val _countdown = MutableStateFlow(3)
    val countdown: StateFlow<Int> = _countdown.asStateFlow()

    private val _phase = MutableStateFlow(OutdoorPhase.COUNTDOWN)
    val phase: StateFlow<OutdoorPhase> = _phase.asStateFlow()

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    private val _saveError = MutableStateFlow<String?>(null)
    val saveError: StateFlow<String?> = _saveError.asStateFlow()

    private var records: List<PersonalRecord> = emptyList()
    var lastRecords: List<PersonalRecord> = emptyList()
        private set

    init {
        if (!session.isActive) session.prepare(type, bodyWeightKg)
        startService()
        viewModelScope.launch {
            progressRepository.observeRecords(uid).catch { emit(emptyList()) }.collect { records = it }
        }
        viewModelScope.launch { runCountdown() }
        viewModelScope.launch {
            healthRepository.snapshot.collect { snap ->
                snap.steps?.let { session.setDailySteps(it) }
                session.setHeartRate(snap.heartRateBpm)
            }
        }
        viewModelScope.launch {
            watchRepository.status.collect { watch ->
                session.setHeartRate(watch.heartRateBpm)
            }
        }
    }

    private suspend fun runCountdown() {
        if ((session.state.value?.elapsedSec ?: 0) > 0) {
            _phase.value = OutdoorPhase.TRACKING
            startService()
            return
        }
        for (n in 3 downTo 1) {
            _countdown.value = n
            delay(1_000)
        }
        _countdown.value = 0
        session.start()
        startService()
        _phase.value = OutdoorPhase.TRACKING
    }

    fun pauseOrResume() {
        val current = session.state.value ?: return
        if (current.paused) session.resume() else session.pause()
    }

    fun toggleLock() {
        val current = session.state.value ?: return
        session.setLocked(!current.locked)
    }

    fun requestFinish() {
        _phase.value = OutdoorPhase.FINISH
    }

    fun cancelFinish() {
        _phase.value = OutdoorPhase.TRACKING
    }

    fun finish(rating: Int?, notes: String) {
        if (_saving.value) return
        val workout = session.buildWorkout(rating, notes)
        if (workout == null) {
            _saveError.value = "Nothing to save yet"
            return
        }
        _saving.value = true
        _saveError.value = null
        session.pause()
        stopService()
        viewModelScope.launch {
            runCatching {
                val compact = downsampleRoute(workout)
                val saved = withContext(Dispatchers.IO) {
                    val stored = workoutRepository.save(uid, compact)
                    val broken = PersonalRecordDetector.detect(stored, records)
                    broken.forEach { progressRepository.saveRecord(uid, it) }
                    lastRecords = broken
                    stored
                }
                session.complete(saved)
                _phase.value = OutdoorPhase.SUMMARY
            }.onFailure {
                _saveError.value = "Couldn't save. Check your connection and try again."
                _phase.value = OutdoorPhase.FINISH
                startService()
                session.resume()
            }
            _saving.value = false
        }
    }

    fun discard() {
        session.discard()
        stopService()
    }

    fun clearSaved() {
        session.clearLastSaved()
    }

    fun ensureLocationTracking() {
        if (_phase.value == OutdoorPhase.COUNTDOWN || _phase.value == OutdoorPhase.TRACKING) startService()
    }

    private fun startService() {
        runCatching {
            appContext.startForegroundService(Intent(appContext, LocationTrackingService::class.java))
        }
    }

    private fun stopService() {
        appContext.stopService(Intent(appContext, LocationTrackingService::class.java))
    }
}

enum class OutdoorPhase { COUNTDOWN, TRACKING, FINISH, SUMMARY }

/** Firestore documents cap at 1 MB; GPS can log thousands of points on the main thread. */
private fun downsampleRoute(workout: Workout, maxPoints: Int = 400): Workout {
    val route = workout.route
    if (route.size <= maxPoints) return workout
    val step = (route.size - 1).toDouble() / (maxPoints - 1)
    val kept = List(maxPoints) { i -> route[(i * step).toInt().coerceIn(0, route.lastIndex)] }
    return workout.copy(route = kept.distinctBy { it.lat to it.lng }.ifEmpty { kept })
}
