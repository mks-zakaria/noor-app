package com.zakaria.noor.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.zakaria.noor.core.HabousTimes
import com.zakaria.noor.core.PrayerService
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory.*
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiPoint
import org.maplibre.geojson.Point
import kotlin.math.*

private const val KAABA_LAT = 21.422487
private const val KAABA_LNG = 39.826206

/** Points of the shortest path over the globe, so the line leaves the user at the true Qibla bearing. */
fun greatCircle(lat1: Double, lng1: Double, lat2: Double, lng2: Double, n: Int = 128): List<Pair<Double, Double>> {
    val (a, b) = Math.toRadians(lat1) to Math.toRadians(lng1); val (c, d) = Math.toRadians(lat2) to Math.toRadians(lng2)
    val w = 2 * asin(sqrt(sin((a - c) / 2).pow(2) + cos(a) * cos(c) * sin((b - d) / 2).pow(2)))
    if (w < 1e-9) return listOf(lat1 to lng1, lat2 to lng2)
    return (0..n).map { i ->
        val f = i / n.toDouble(); val p = sin((1 - f) * w) / sin(w); val q = sin(f * w) / sin(w)
        val x = p * cos(a) * cos(b) + q * cos(c) * cos(d); val y = p * cos(a) * sin(b) + q * cos(c) * sin(d); val z = p * sin(a) + q * sin(c)
        Math.toDegrees(atan2(z, sqrt(x * x + y * y))) to Math.toDegrees(atan2(y, x))
    }
}

/** Qibla without the compass: the map is turned so the Qibla is up, and streets show the way. Map data comes from OpenFreeMap. */
@Composable
fun QiblaMapScreen() {
    val place = state.place ?: return; val nav = LocalNav.current; val context = LocalContext.current
    val bearing = remember(place) { PrayerService.qibla(place.lat, place.lng) }
    val street = remember(place) { CameraPosition.Builder().target(LatLng(place.lat, place.lng)).zoom(15.5).bearing(bearing).build() }
    val density = context.resources.displayMetrics.density
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var failed by remember { mutableStateOf(false) }
    var drawn by remember { mutableStateOf(false) }
    fun load(m: MapLibreMap) {
        failed = false
        m.setStyle("https://tiles.openfreemap.org/styles/liberty") { style ->
            // Only the way to the Kaaba matters here.
            style.layers.map { it.id }.filter { it.startsWith("boundary") }.forEach { style.removeLayer(it) }
            val me = Point.fromLngLat(place.lng, place.lat); val kaaba = Point.fromLngLat(KAABA_LNG, KAABA_LAT)
            style.addSource(GeoJsonSource("path", LineString.fromLngLats(greatCircle(place.lat, place.lng, KAABA_LAT, KAABA_LNG).map { Point.fromLngLat(it.second, it.first) })))
            style.addLayer(LineLayer("path", "path").withProperties(lineColor("#0E7A5F"), lineWidth(5f), lineCap("round")))
            style.addSource(GeoJsonSource("ends", MultiPoint.fromLngLats(listOf(me, kaaba))))
            style.addLayer(CircleLayer("ends", "ends").withProperties(circleColor("#C99A3B"), circleRadius(9f), circleStrokeColor("#FFFFFF"), circleStrokeWidth(3f)))
        }
    }
    val view = remember {
        MapLibre.getInstance(context)
        MapView(context).apply {
            onCreate(null)
            addOnDidFailLoadingMapListener { failed = true }
            addOnDidFinishRenderingMapListener { fully -> if (fully && map?.style != null) drawn = true }
            getMapAsync { m ->
                m.cameraPosition = street
                m.uiSettings.setCompassMargins(0, (64 * density).toInt(), (12 * density).toInt(), 0)
                load(m)
                map = m
            }
        }
    }
    DisposableEffect(view) { view.onStart(); view.onResume(); onDispose { view.onPause(); view.onStop(); view.onDestroy() } }
    // Without internet MapLibre waits and reports nothing, so the connection is watched here until the streets are drawn.
    LaunchedEffect(drawn) {
        val net = context.getSystemService(android.net.ConnectivityManager::class.java); var offline = false
        while (!drawn) {
            kotlinx.coroutines.delay(1000)
            if (net.activeNetwork == null) { offline = true; failed = true } else if (offline) { offline = false; map?.let(::load) }
        }
        failed = false
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView({ view }, Modifier.fillMaxSize())
        Box(Modifier.statusBarsPadding().padding(12.dp)) { RoundButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Back", C.text, nav::back) }
        if (failed) Column(Modifier.align(Alignment.Center).padding(32.dp).padding(bottom = 120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t("net.offline"), color = androidx.compose.ui.graphics.Color.Black, textAlign = TextAlign.Center)   // the empty map is always light
            TextButton({ map?.let(::load) }) { Text(t("common.retry")) }
        }
        Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), color = C.card.copy(alpha = 0.95f)) {
            Column(Modifier.navigationBarsPadding().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(t("qibla.mapHint"), color = C.text, textAlign = TextAlign.Center)
                Small(t("qibla.mapDistance", HabousTimes.distanceKm(place.lat, place.lng, KAABA_LAT, KAABA_LNG).roundToInt(), bearing.roundToInt()))
                Row {
                    TextButton({ map?.animateCamera(CameraUpdateFactory.newCameraPosition(street)) }) { Text(t("qibla.mapRecenter")) }
                    TextButton({ map?.animateCamera(CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder().include(LatLng(place.lat, place.lng)).include(LatLng(KAABA_LAT, KAABA_LNG)).build(), 0.0, 0.0, (40 * density).toInt(), (110 * density).toInt(), (40 * density).toInt(), (230 * density).toInt())) }) { Text(t("qibla.mapRoute")) }
                }
                Small("OpenFreeMap © OpenMapTiles · Data © OpenStreetMap contributors")
            }
        }
    }
}
