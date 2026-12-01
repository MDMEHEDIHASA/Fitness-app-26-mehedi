package com.unh.fitnesstracker.ui.outdoor

import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.unh.fitnesstracker.FitnessApp
import com.unh.fitnesstracker.ui.workout.WorkoutFormat

class LocationTrackingService : Service() {

    private val client by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private var lastNotifyElapsed = 0L
    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val app = application as? FitnessApp ?: return
            val session = app.container.outdoorSession
            result.locations.forEach { session.onLocation(it) }
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastNotifyElapsed < 4_000L) return
            lastNotifyElapsed = now
            val state = session.state.value
            if (state != null) {
                val notification = app.container.appNotifier.outdoorOngoing(
                    state.name,
                    "${WorkoutFormat.clock(state.elapsedSec)} · ${(state.distanceM / 1000).let { "%.2f km".format(it) }}",
                )
                startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            }
        }
    }

    @SuppressLint("MissingPermission")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as FitnessApp
        val session = app.container.outdoorSession
        val state = session.state.value
        val notification = app.container.appNotifier.outdoorOngoing(
            state?.name ?: "Outdoor workout",
            "Tracking GPS",
        )
        startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000L)
            .setMinUpdateIntervalMillis(500L)
            .setMinUpdateDistanceMeters(0f)
            .setWaitForAccurateLocation(false)
            .build()
        runCatching {
            client.lastLocation.addOnSuccessListener { location ->
                location?.let(session::onLocation)
            }
            client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
                .addOnSuccessListener { location -> location?.let(session::onLocation) }
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
        }
        return START_STICKY
    }

    override fun onDestroy() {
        client.removeLocationUpdates(callback)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ID = 42
    }
}
