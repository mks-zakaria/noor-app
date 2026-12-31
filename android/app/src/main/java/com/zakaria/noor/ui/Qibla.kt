package com.zakaria.noor.ui

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zakaria.noor.core.PrayerService
import com.zakaria.noor.data.Place
import kotlin.math.abs
import kotlin.math.roundToInt

/** [heading]: degrees clockwise from TRUE north, or null before the first reading. [weak]: needs calibrating. */
/** [heading] is read while drawing, so a turning phone redraws the dial and not the page. */
private class Compass(val available: Boolean, val heading: State<Float?>, val weak: Boolean)

@Composable
private fun rememberCompass(place: Place): Compass {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    val sensor = remember { manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }
    val heading = remember { mutableStateOf<Float?>(null) }
    var weak by remember { mutableStateOf(false) }
    val onScreen = LocalOnScreen.current
    DisposableEffect(place, onScreen) {
        if (!onScreen) return@DisposableEffect onDispose {}
        // The sensor gives magnetic north; the Qibla bearing is from true north.
        val declination = GeomagneticField(place.lat.toFloat(), place.lng.toFloat(), 0f, System.currentTimeMillis()).declination
        val listener = object : SensorEventListener {
            private val r = FloatArray(9); private val turned = FloatArray(9); private val o = FloatArray(3)
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(r, e.values)
                val (x, y) = when (context.display.rotation) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(r, x, y, turned)
                SensorManager.getOrientation(turned, o)
                val h = (Math.toDegrees(o[0].toDouble()).toFloat() + declination + 360) % 360
                val old = heading.value
                if (old == null) { heading.value = h; return }
                val turn = ((h - old + 540) % 360) - 180                 // the short way round
                if (abs(turn) > 0.2f) heading.value = (old + turn * 0.25f + 360) % 360
            }
            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) { weak = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW }
        }
        sensor?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        onDispose { manager.unregisterListener(listener) }
    }
    return Compass(sensor != null, heading, weak)
}

@Composable
fun QiblaScreen() {
    val place = state.place
    Page(t("qibla.title"), back = false) {
        if (place == null) { item { LocationCard() }; return@Page }
        item {
            val compass = rememberCompass(place)
            val bearing = remember(place) { PrayerService.qibla(place.lat, place.lng) }
            fun angle() = ((bearing.toFloat() - (compass.heading.value ?: 0f)) % 360 + 360) % 360
            // Never say "aligned" on a compass that is known to be off.
            val aligned by remember(compass.weak, bearing) { derivedStateOf { compass.heading.value != null && !compass.weak && angle().let { it < 5 || it > 355 } } }
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(18.dp), Alignment.CenterHorizontally) {
                Small(t("qibla.instruction"), align = TextAlign.Center)
                Dial({ compass.heading.value ?: 0f }, ::angle, aligned)
                Title("${bearing.roundToInt()}° ${t("qibla.fromNorth")}")
                if (compass.available) Text(t(if (aligned) "qibla.aligned" else "qibla.turn"), color = if (aligned) C.primary else C.secondary, textAlign = TextAlign.Center)
                else Small(t("qibla.noCompass"), color = C.danger)
                val nav = LocalNav.current
                androidx.compose.material3.OutlinedButton({ nav.open(Screen.QiblaMap) }) { Icon(Icons.Default.Map, null, Modifier.padding(end = 8.dp).size(18.dp)); Text(t("qibla.showMap")) }
                if (compass.weak) Panel {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.Warning, null, tint = C.accent)
                        Column { Title(t("qibla.calibrateTitle")); Small(t("qibla.calibrateBody", 20)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Dial(heading: () -> Float, angle: () -> Float, aligned: Boolean) {
    val card = C.card; val line = C.border; val tick = C.secondary
    Box(Modifier.size(290.dp), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(card); drawCircle(line, style = Stroke(2.dp.toPx()))
            for (i in 0 until 12) rotate(i * 30f - heading()) {
                val len = if (i % 3 == 0) 16.dp.toPx() else 8.dp.toPx()
                drawLine(tick, Offset(center.x, 8.dp.toPx()), Offset(center.x, 8.dp.toPx() + len), 2.dp.toPx())
            }
        }
        Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = -heading() }, Alignment.TopCenter) {
            Text("N", Modifier.padding(top = 28.dp), color = C.secondary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Column(Modifier.fillMaxSize().graphicsLayer { rotationZ = angle() }.padding(top = 50.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Navigation, null, Modifier.size(64.dp), if (aligned) C.primary else C.accent)
            Text("🕋", fontSize = 26.sp)
        }
    }
}
