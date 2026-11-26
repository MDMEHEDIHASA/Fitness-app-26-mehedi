package com.unh.fitnesstracker.data.repository

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.unh.fitnesstracker.data.model.DailyStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class HealthSnapshot(
    val steps: Int? = null,
    val heartRateBpm: Int? = null,
    val restingHr: Int? = null,
    val source: String = "",
)

class HealthRepository(
    context: Context,
    private val db: FirebaseFirestore,
    private val scope: CoroutineScope,
) {
    private val app = context.applicationContext
    private val sensors = app.getSystemService(SensorManager::class.java)
    private val _snapshot = MutableStateFlow(HealthSnapshot())
    val snapshot: StateFlow<HealthSnapshot> = _snapshot.asStateFlow()

    private var stepBaseline: Float? = null
    private var sensorSteps = 0
    private var uid: String? = null

    private val stepListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val total = event.values.firstOrNull() ?: return
            val baseline = stepBaseline ?: total.also { stepBaseline = it }
            sensorSteps = (total - baseline).toInt().coerceAtLeast(0)
            val current = _snapshot.value
            if (current.steps == null || current.source == "PHONE") {
                _snapshot.value = current.copy(steps = sensorSteps, source = "PHONE")
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun start(uid: String) {
        this.uid = uid
        sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)?.let {
            sensors.registerListener(stepListener, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
        scope.launch(Dispatchers.IO) {
            while (isActive && this@HealthRepository.uid == uid) {
                refresh(uid)
                delay(60_000)
            }
        }
    }

    fun stop() {
        uid = null
        runCatching { sensors.unregisterListener(stepListener) }
    }

    suspend fun stepsToday(): Int? {
        refresh(uid ?: return _snapshot.value.steps)
        return _snapshot.value.steps
    }

    fun observeDaily(uid: String) =
        db.collection(UserRepository.USERS).document(uid).collection(DAILY)
            .observe { snapshot ->
                snapshot.documents.mapNotNull { it.toData(DailyStats::class.java)?.copy(id = it.id) }
            }

    suspend fun refresh(uid: String) {
        val zone = ZoneId.systemDefault()
        val start = LocalDate.now().atStartOfDay(zone).toInstant()
        val end = Instant.now()
        var steps = _snapshot.value.steps
        var hr = _snapshot.value.heartRateBpm
        var resting = _snapshot.value.restingHr
        var source = _snapshot.value.source.ifBlank { if (steps != null) "PHONE" else "" }

        runCatching {
            if (HealthConnectClient.getSdkStatus(app) != HealthConnectClient.SDK_AVAILABLE) return@runCatching
            val client = HealthConnectClient.getOrCreate(app)
            val granted = client.permissionController.getGrantedPermissions()
            if (HealthPermission.getReadPermission(StepsRecord::class) in granted) {
                val request = ReadRecordsRequest(
                    recordType = StepsRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                )
                val total = client.readRecords(request).records.sumOf { it.count }
                if (total > 0) {
                    steps = total.toInt()
                    source = "HEALTH_CONNECT"
                }
            }
            if (HealthPermission.getReadPermission(HeartRateRecord::class) in granted) {
                val request = ReadRecordsRequest(
                    recordType = HeartRateRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(end.minusSeconds(30 * 60), end),
                )
                val last = client.readRecords(request).records
                    .flatMap { it.samples }
                    .maxByOrNull { it.time }
                    ?.beatsPerMinute
                if (last != null) hr = last.toInt()
            }
            if (HealthPermission.getReadPermission(RestingHeartRateRecord::class) in granted) {
                val request = ReadRecordsRequest(
                    recordType = RestingHeartRateRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(end.minusSeconds(24 * 3600), end),
                )
                val last = client.readRecords(request).records.maxByOrNull { it.time }?.beatsPerMinute
                if (last != null) resting = last.toInt()
            }
        }.onFailure { Log.w(TAG, "Health Connect read failed", it) }

        if (steps == null && sensorSteps > 0) {
            steps = sensorSteps
            source = "PHONE"
        }
        _snapshot.value = HealthSnapshot(steps, hr, resting, source)
        persistToday(uid, steps ?: 0, resting ?: 0)
    }

    private suspend fun persistToday(uid: String, steps: Int, restingHr: Int) {
        if (steps == 0 && restingHr == 0) return
        val date = LocalDate.now().toString()
        val stats = DailyStats(
            id = date,
            date = date,
            steps = steps,
            restingHr = restingHr,
            recordedAt = System.currentTimeMillis(),
        )
        runCatching {
            db.collection(UserRepository.USERS).document(uid).collection(DAILY)
                .document(date)
                .set(stats, SetOptions.merge())
                .await()
        }.onFailure { Log.w(TAG, "Could not persist daily stats", it) }
    }

    fun healthConnectAvailable(): Boolean =
        HealthConnectClient.getSdkStatus(app) == HealthConnectClient.SDK_AVAILABLE

    companion object {
        const val DAILY = "dailyStats"
        private const val TAG = "HealthRepository"

        val readPermissions = setOf(
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getReadPermission(HeartRateRecord::class),
            HealthPermission.getReadPermission(RestingHeartRateRecord::class),
        )
    }
}
