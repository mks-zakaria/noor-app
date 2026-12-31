package com.zakaria.noor.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.*

/**
 * Morocco's times computed the way the Ministry of Habous computes its official timetable
 * (habous.gov.ma). See the iOS `HabousTimes` and `ios/tools/habous/README.md` for how the
 * rules and the 190 cities' horizons were fitted.
 */
object HabousTimes {
    /** [c] ministry code, [n] Arabic name, [hr]/[hs] horizon depression at sunrise / Maghrib, [plat]/[plng] the town. */
    @Serializable
    data class City(val c: Int, val n: String, val lat: Double, val lng: Double, val hr: Double, val hs: Double,
                    val plat: Double, val plng: Double)

    private const val FAJR = 19.0
    private const val ISHA = 17.0
    /** Minutes added before rounding (fajr, sunrise, dhuhr, asr, maghrib, isha). */
    private val offsets = listOf(-0.5, -0.24, 5.0, 0.2, 1.02, 0.0)

    var cities: List<City> = emptyList(); private set
    fun load(json: String) { cities = Json { ignoreUnknownKeys = true }.decodeFromString(json) }

    fun nearestCity(lat: Double, lng: Double, maxKm: Double = 120.0): City? =
        cities.map { it to distanceKm(lat, lng, it.plat, it.plng) }.filter { it.second <= maxKm }.minByOrNull { it.second }?.first

    /** Order: fajr, sunrise, dhuhr, asr, maghrib, isha. Without a city: the point itself, with the median horizon. */
    fun times(city: City?, lat: Double, lng: Double, date: LocalDate, utcOffsetMinutes: Int): List<Instant>? {
        val y = date.year; val m = date.monthValue; val d = date.dayOfMonth
        val la = city?.lat ?: lat; val lo = city?.lng ?: lng
        val raw = listOf(
            Solar.atAltitude(y, m, d, la, lo, -FAJR, false) ?: return null,
            Solar.atAltitude(y, m, d, la, lo, -(city?.hr ?: 1.8), false) ?: return null,
            Solar.transit(y, m, d, lo),
            Solar.atAltitude(y, m, d, la, lo, Solar.asrAltitude(y, m, d, la, lo), true) ?: return null,
            Solar.atAltitude(y, m, d, la, lo, -(city?.hs ?: 1.8), true) ?: return null,
            Solar.atAltitude(y, m, d, la, lo, -ISHA, true) ?: return null,
        )
        val midnight = date.atStartOfDay(ZoneOffset.UTC).toInstant()
        return raw.zip(offsets) { t, o ->
            val x = t + o + utcOffsetMinutes
            val local = floor(abs(x) + 0.5) * sign(x)            // round half away from zero, like iOS
            midnight.plusSeconds(((local - utcOffsetMinutes) * 60).toLong())
        }
    }

    fun distanceKm(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val r = PI / 180
        val a = sin((la2 - la1) * r / 2).pow(2) + cos(la1 * r) * cos(la2 * r) * sin((lo2 - lo1) * r / 2).pow(2)
        return 6371 * 2 * atan2(sqrt(a), sqrt(1 - a))
    }
}
