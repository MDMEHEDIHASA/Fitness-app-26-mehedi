package com.unh.fitnesstracker.wear

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.MutableStateFlow

class WearMainActivity : ComponentActivity(), SensorEventListener {

    private val heartRate = MutableStateFlow<Int?>(null)
    private val steps = MutableStateFlow<Int?>(null)
    private val connected = MutableStateFlow(false)
    private var sensorManager: SensorManager? = null
    private var stepBaseline: Float? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { startSensors() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(this@WearMainActivity, Manifest.permission.BODY_SENSORS)
                != PackageManager.PERMISSION_GRANTED
            ) add(Manifest.permission.BODY_SENSORS)
            if (ContextCompat.checkSelfPermission(this@WearMainActivity, Manifest.permission.ACTIVITY_RECOGNITION)
                != PackageManager.PERMISSION_GRANTED
            ) add(Manifest.permission.ACTIVITY_RECOGNITION)
        }
        if (needed.isEmpty()) startSensors() else permissionLauncher.launch(needed.toTypedArray())
        refreshPhoneConnection()
        setContent {
            val hr by heartRate.collectAsState()
            val stepCount by steps.collectAsState()
            val phone by connected.collectAsState()
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("Fitness Tracker", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(if (phone) "Connected to phone" else "Looking for phone…", fontSize = 14.sp)
                        Text("HR  ${hr?.let { "$it bpm" } ?: "--"}", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text("Steps  ${stepCount ?: "--"}", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        startSensors()
        refreshPhoneConnection()
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val sensorEvent = event ?: return
        when (sensorEvent.sensor.type) {
            Sensor.TYPE_HEART_RATE -> {
                val bpm = sensorEvent.values.firstOrNull()?.toInt() ?: return
                if (bpm > 0) {
                    heartRate.value = bpm
                    publish("/hr", "bpm", bpm)
                    sendMessage("/hr", bpm.toString())
                }
            }
            Sensor.TYPE_STEP_COUNTER -> {
                val total = sensorEvent.values.firstOrNull() ?: return
                val baseline = stepBaseline ?: total.also { stepBaseline = it }
                val count = (total - baseline).toInt().coerceAtLeast(0)
                steps.value = count
                publish("/steps", "count", count)
                sendMessage("/steps", count.toString())
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun startSensors() {
        val manager = sensorManager ?: return
        manager.getDefaultSensor(Sensor.TYPE_HEART_RATE)?.let {
            manager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
        manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)?.let {
            manager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    private fun refreshPhoneConnection() {
        Wearable.getNodeClient(this).connectedNodes
            .addOnSuccessListener { nodes -> connected.value = nodes.isNotEmpty() }
            .addOnFailureListener { connected.value = false }
    }

    private fun publish(path: String, key: String, value: Int) {
        runCatching {
            val request = PutDataMapRequest.create(path)
            request.dataMap.putInt(key, value)
            request.dataMap.putLong("t", System.currentTimeMillis())
            Wearable.getDataClient(this).putDataItem(request.asPutDataRequest().setUrgent())
        }
    }

    private fun sendMessage(path: String, payload: String) {
        Wearable.getNodeClient(this).connectedNodes.addOnSuccessListener { nodes ->
            connected.value = nodes.isNotEmpty()
            nodes.forEach { node ->
                Wearable.getMessageClient(this).sendMessage(node.id, path, payload.toByteArray())
            }
        }
    }
}
