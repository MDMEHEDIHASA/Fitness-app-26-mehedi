package com.unh.fitnesstracker.ui.outdoor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.unh.fitnesstracker.R
import com.unh.fitnesstracker.data.model.RoutePoint
import com.unh.fitnesstracker.data.session.GpsMath

@Composable
fun RouteMap(route: List<RoutePoint>, modifier: Modifier = Modifier) {
    val key = stringResource(R.string.google_maps_key)
    if (key.isBlank()) {
        CanvasRouteMap(route, modifier)
    } else {
        GoogleRouteMap(route, modifier)
    }
}

@Composable
private fun GoogleRouteMap(route: List<RoutePoint>, modifier: Modifier) {
    if (!GpsMath.hasDrawnRoute(route)) {
        CanvasRouteMap(route, modifier)
        return
    }
    val points = route.map { LatLng(it.lat, it.lng) }
    val last = points.lastOrNull() ?: LatLng(43.134, -70.926)
    val camera = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(last, 16f)
    }
    LaunchedEffect(last) {
        camera.animate(CameraUpdateFactory.newLatLng(last))
    }
    GoogleMap(
        modifier = modifier,
        cameraPositionState = camera,
        uiSettings = MapUiSettings(zoomControlsEnabled = false, myLocationButtonEnabled = false),
    ) {
        if (points.size >= 2) Polyline(points = points, color = Color(0xFF1565C0), width = 8f)
        if (points.isNotEmpty()) Marker(state = MarkerState(points.last()), title = "You")
    }
}

@Composable
private fun CanvasRouteMap(route: List<RoutePoint>, modifier: Modifier) {
    val line = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(modifier.background(track), contentAlignment = Alignment.Center) {
        if (!GpsMath.hasDrawnRoute(route)) {
            Text(
                if (route.isEmpty()) {
                    "No GPS route yet. Allow location, or on an emulator play a GPS route (⋯ → Location → Routes)."
                } else {
                    "GPS locked, but the phone did not move. Distance stays 0 until you walk or simulate a route."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
            return@Box
        }
        Canvas(Modifier.fillMaxSize()) {
            val lats = route.map { it.lat }
            val lngs = route.map { it.lng }
            val minLat = lats.min()
            val maxLat = lats.max()
            val minLng = lngs.min()
            val maxLng = lngs.max()
            val latSpan = (maxLat - minLat).coerceAtLeast(0.0004)
            val lngSpan = (maxLng - minLng).coerceAtLeast(0.0004)
            val pad = size.minDimension * 0.12f
            fun x(lng: Double) = pad + ((lng - minLng) / lngSpan).toFloat() * (size.width - 2 * pad)
            fun y(lat: Double) = size.height - pad - ((lat - minLat) / latSpan).toFloat() * (size.height - 2 * pad)
            val path = Path()
            path.moveTo(x(route.first().lng), y(route.first().lat))
            route.drop(1).forEach { path.lineTo(x(it.lng), y(it.lat)) }
            drawPath(path, color = line, style = Stroke(width = 8f, cap = StrokeCap.Round))
            val last = route.last()
            drawCircle(line, radius = 14f, center = Offset(x(last.lng), y(last.lat)))
        }
    }
}
