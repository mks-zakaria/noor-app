package com.zakaria.noor

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location as Fix
import android.location.LocationManager

import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import com.zakaria.noor.data.Place
import com.zakaria.noor.notify.Alarms
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/** One-shot position from Android's own location service: no Google Play services, nothing sent to us. */
object Locator {
    val permissions = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    fun allowed(c: Context) = permissions.any { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    @SuppressLint("MissingPermission")
    suspend fun update(app: NoorApp) {
        if (!allowed(app)) return
        val manager = app.getSystemService(LocationManager::class.java)
        val providers = manager.getProviders(true)
        var fix: Fix? = providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .filter { System.currentTimeMillis() - it.time < 5 * 60_000 }.maxByOrNull { it.time }
        for (p in listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)) {
            if (fix != null) break
            if (p !in providers) continue
            fix = withTimeoutOrNull(20_000) {
                suspendCancellableCoroutine { k ->
                    val cancel = CancellationSignal()
                    k.invokeOnCancellation { cancel.cancel() }
                    runCatching { LocationManagerCompat.getCurrentLocation(manager, p, cancel, app.mainExecutor) { if (k.isActive) k.resume(it) } }
                        .onFailure { if (k.isActive) k.resume(null) }
                }
            }
        }
        val f = fix ?: return
        val old = app.state.place
        // Keep the known town until the geocoder answers, unless the user has really moved.
        val near = old != null && com.zakaria.noor.core.HabousTimes.distanceKm(old.lat, old.lng, f.latitude, f.longitude) < 20
        app.state.place = Place(f.latitude, f.longitude, if (near) old!!.name else "", if (near) old!!.country else "")
        name(app, f.latitude, f.longitude)?.let { app.state.place = it }
        Alarms.reschedule(app)
    }

    /** The town name comes from Google's service: about 1 km is precise enough for it. */
    private fun rough(degrees: Double) = Math.round(degrees * 100) / 100.0

    @Suppress("DEPRECATION")
    private suspend fun name(app: NoorApp, lat: Double, lng: Double): Place? = withContext(Dispatchers.IO) {
        runCatching {
            Geocoder(app, Locale.forLanguageTag(app.state.lang)).getFromLocation(rough(lat), rough(lng), 1)?.firstOrNull()?.let {
                Place(lat, lng, it.locality ?: it.subAdminArea ?: it.adminArea ?: "", it.countryCode ?: "")
            }
        }.getOrNull()
    }
}
