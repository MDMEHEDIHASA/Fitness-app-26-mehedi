package com.unh.fitnesstracker.ui.outdoor

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.unh.fitnesstracker.data.model.RoutePoint
import com.unh.fitnesstracker.data.session.GpsMath

/**
 * Live outdoor map. Uses OpenStreetMap/Esri tiles so it works without a Google Maps API key.
 */
@Composable
fun RouteMap(
    route: List<RoutePoint>,
    modifier: Modifier = Modifier,
    lastLat: Double? = null,
    lastLng: Double? = null,
    myLocationEnabled: Boolean = false,
    followCamera: Boolean = true,
) {
    val context = LocalContext.current
    var seedLat by remember { mutableStateOf<Double?>(null) }
    var seedLng by remember { mutableStateOf<Double?>(null) }
    val hasLocationPermission = myLocationEnabled && (
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    LaunchedEffect(hasLocationPermission) {
        if (!hasLocationPermission || GpsMath.isValidLatLng(lastLat, lastLng)) return@LaunchedEffect
        requestLastKnownFix(context) { lat, lng ->
            seedLat = lat
            seedLng = lng
        }
    }

    val cameraLat = when {
        GpsMath.isValidLatLng(lastLat, lastLng) -> lastLat
        GpsMath.isValidLatLng(seedLat, seedLng) -> seedLat
        else -> DefaultMapCenterLat
    }!!
    val cameraLng = when {
        GpsMath.isValidLatLng(lastLat, lastLng) -> lastLng
        GpsMath.isValidLatLng(seedLat, seedLng) -> seedLng
        else -> DefaultMapCenterLng
    }!!

    Box(modifier) {
        OsmStreetMap(
            route = route,
            lastLat = cameraLat,
            lastLng = cameraLng,
            followCamera = followCamera,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@SuppressLint("MissingPermission")
private fun requestLastKnownFix(context: Context, onFix: (Double, Double) -> Unit) {
    runCatching {
        LocationServices.getFusedLocationProviderClient(context).lastLocation
            .addOnSuccessListener { loc ->
                if (loc != null && GpsMath.isValidLatLng(loc.latitude, loc.longitude)) {
                    onFix(loc.latitude, loc.longitude)
                }
            }
    }
}
