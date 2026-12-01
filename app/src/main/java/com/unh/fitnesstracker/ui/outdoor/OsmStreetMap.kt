package com.unh.fitnesstracker.ui.outdoor

import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.unh.fitnesstracker.data.model.RoutePoint
import com.unh.fitnesstracker.data.session.GpsMath
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.File

/** Durham / UNH area — streets render here even before GPS arrives. */
internal val DefaultMapCenterLat = 43.134
internal val DefaultMapCenterLng = -70.926

/** Esri World Street Map — no API key. URL is /tile/{z}/{y}/{x}. */
private val EsriStreets = object : OnlineTileSourceBase(
    "EsriWorldStreet",
    1,
    19,
    256,
    "",
    arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/"),
    "© Esri",
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        val z = MapTileIndex.getZoom(pMapTileIndex)
        val x = MapTileIndex.getX(pMapTileIndex)
        val y = MapTileIndex.getY(pMapTileIndex)
        return "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$z/$y/$x"
    }
}

/**
 * Native street map. Does not use Google Maps, so no Cloud API key is required.
 */
@Composable
internal fun OsmStreetMap(
    route: List<RoutePoint>,
    lastLat: Double?,
    lastLng: Double?,
    followCamera: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val centerLat = if (GpsMath.isValidLatLng(lastLat, lastLng)) lastLat!! else DefaultMapCenterLat
    val centerLng = if (GpsMath.isValidLatLng(lastLat, lastLng)) lastLng!! else DefaultMapCenterLng
    val mapView = remember {
        Configuration.getInstance().apply {
            userAgentValue = "FitnessTracker/1.0 (${context.packageName})"
            osmdroidBasePath = File(context.cacheDir, "osmdroid")
            osmdroidTileCache = File(context.cacheDir, "osmdroid/tiles")
            load(context, context.getSharedPreferences("osmdroid", android.content.Context.MODE_PRIVATE))
        }
        MapView(context).apply {
            setTileSource(EsriStreets)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 3.0
            maxZoomLevel = 19.0
            controller.setZoom(16.5)
            controller.setCenter(GeoPoint(DefaultMapCenterLat, DefaultMapCenterLng))
            setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
            isTilesScaledToDpi = true
            overlayManager.tilesOverlay.loadingBackgroundColor = Color.parseColor("#E4E9EE")
            overlayManager.tilesOverlay.loadingLineColor = Color.parseColor("#C5CED6")
            val line = Polyline().apply {
                outlinePaint.color = Color.parseColor("#1B6D4F")
                outlinePaint.strokeWidth = 14f
                outlinePaint.strokeCap = Paint.Cap.ROUND
                outlinePaint.strokeJoin = Paint.Join.ROUND
                outlinePaint.isAntiAlias = true
            }
            val pin = Marker(this).apply {
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = locationDot()
                setInfoWindow(null)
            }
            overlays.add(line)
            overlays.add(pin)
            tag = OsmLayers(line, pin)
        }
    }

    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        mapView.onResume()
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onPause()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { mapView },
        update = { map ->
            val layers = map.tag as OsmLayers
            val here = GeoPoint(centerLat, centerLng)
            layers.pin.position = here
            val pts = if (route.size <= 400) route else {
                val step = (route.size - 1).toDouble() / 399.0
                List(400) { i -> route[(i * step).toInt().coerceIn(0, route.lastIndex)] }
            }
            layers.line.setPoints(pts.map { GeoPoint(it.lat, it.lng) })
            if (followCamera) {
                map.controller.setCenter(here)
                if (map.zoomLevelDouble < 15.0) map.controller.setZoom(16.5)
            } else if (pts.size >= 2) {
                map.post {
                    runCatching { map.zoomToBoundingBox(layers.line.bounds, false, 80) }
                }
            }
            map.invalidate()
        },
    )
}

private data class OsmLayers(val line: Polyline, val pin: Marker)

private fun locationDot(): GradientDrawable =
    GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(Color.parseColor("#1A73E8"))
        setStroke(6, Color.WHITE)
        setSize(36, 36)
    }
