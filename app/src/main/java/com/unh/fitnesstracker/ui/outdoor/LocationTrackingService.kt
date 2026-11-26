package com.unh.fitnesstracker.ui.outdoor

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
import com.unh.fitnesstracker.FitnessApp
import com.unh.fitnesstracker.ui.notify.AppNotifier
import com.unh.fitnesstracker.ui.workout.WorkoutFormat

class LocationTrackingService : Service() {

    private val client by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val app = application as? FitnessApp ?: return
            result.lastLocation?.let { app.container.outdoorSession.onLocation(it) }
            val state = app.container.outdoorSession.state.value
            if (state != null) {
                val notification = app.container.appNotifier.outdoorOngoing(
                    state.name,
                    "${WorkoutFormat.clock(state.elapsedSec)} · ${(state.distanceM / 1000).let { "%.2f km".format(it) }}",
                )
                startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as FitnessApp
        val state = app.container.outdoorSession.state.value
        val notification = app.container.appNotifier.outdoorOngoing(
            state?.name ?: "Outdoor workout",
            "Tracking GPS",
        )
        startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2_000L)
            .setMinUpdateIntervalMillis(1_000L)
            .setMinUpdateDistanceMeters(0f)
            .setWaitForAccurateLocation(false)
            .build()
        runCatching {
            client.lastLocation.addOnSuccessListener { location ->
                location?.let { app.container.outdoorSession.onLocation(it) }
            }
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
