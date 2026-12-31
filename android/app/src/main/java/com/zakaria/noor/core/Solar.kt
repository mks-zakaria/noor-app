package com.zakaria.noor.core

import kotlin.math.*

/** NOAA / Meeus solar position. Times are minutes after 00:00 UTC of the Gregorian date. Port of the iOS `Solar`. */
object Solar {
    private const val R = PI / 180
    data class Sun(val dec: Double, val eot: Double)

    fun julianDay(y0: Int, m0: Int, d: Int): Double {
        var y = y0; var m = m0
        if (m <= 2) { y -= 1; m += 12 }
        val a = y / 100; val b = 2 - a + a / 4
        return (365.25 * (y + 4716)).toInt().toDouble() + (30.6001 * (m + 1)).toInt() + (d + b) - 1524.5
    }

    fun sun(jd: Double): Sun {
        val t = (jd - 2451545.0) / 36525
        val l0 = (280.46646 + t * (36000.76983 + 0.0003032 * t)).rem(360.0)
        val mA = 357.52911 + t * (35999.05029 - 0.0001537 * t)
        val e = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)
        val c = sin(mA * R) * (1.914602 - t * (0.004817 + 0.000014 * t)) + sin(2 * mA * R) * (0.019993 - 0.000101 * t) +
            sin(3 * mA * R) * 0.000289
        val om = 125.04 - 1934.136 * t
        val lam = l0 + c - 0.00569 - 0.00478 * sin(om * R)
        val eps = 23 + (26 + (21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))) / 60) / 60 + 0.00256 * cos(om * R)
        val dec = asin(sin(eps * R) * sin(lam * R)) / R
        val yv = tan(eps * R / 2).pow(2)
        val eot = 4 / R * (yv * sin(2 * l0 * R) - 2 * e * sin(mA * R) + 4 * e * yv * sin(mA * R) * cos(2 * l0 * R) -
            0.5 * yv * yv * sin(4 * l0 * R) - 1.25 * e * e * sin(2 * mA * R))
        return Sun(dec, eot)
    }

    fun transit(y: Int, m: Int, d: Int, lng: Double): Double {
        val j0 = julianDay(y, m, d)
        var tt = 720 - 4 * lng
        repeat(3) { tt = 720 - 4 * lng - sun(j0 + tt / 1440).eot }
        return tt
    }

    /** When the sun's centre is at [alt] degrees; null if it never gets there that day. */
    fun atAltitude(y: Int, m: Int, d: Int, lat: Double, lng: Double, alt: Double, afterTransit: Boolean): Double? {
        val j0 = julianDay(y, m, d)
        var ev = transit(y, m, d, lng) + if (afterTransit) 360 else -360
        repeat(4) {
            val s = sun(j0 + ev / 1440)
            val cosH = (sin(alt * R) - sin(lat * R) * sin(s.dec * R)) / (cos(lat * R) * cos(s.dec * R))
            if (cosH < -1 || cosH > 1) return null
            val h = acos(cosH) / R
            ev = 720 - 4 * lng - s.eot + if (afterTransit) 4 * h else -4 * h
        }
        return ev
    }

    /** Sun altitude at Asr (shadow = object length + noon shadow; Maliki / Shafi). */
    fun asrAltitude(y: Int, m: Int, d: Int, lat: Double, lng: Double): Double {
        val dec = sun(julianDay(y, m, d) + transit(y, m, d, lng) / 1440).dec
        return atan(1 / (1 + tan(abs(lat - dec) * R))) / R
    }
}
