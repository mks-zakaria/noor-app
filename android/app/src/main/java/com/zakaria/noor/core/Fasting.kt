package com.zakaria.noor.core

import java.time.Instant
import java.time.LocalDate

/** The next end of suhoor (Fajr) or iftar (Maghrib) of a Ramadan. [other]: the day's other fasting time. */
data class Fasting(val iftar: Boolean, val at: Instant, val day: Int, val other: Instant) {
    companion object {
        fun next(now: Instant, c: PrayerConfig, hijriOffset: Int): Fasting? {
            val today = now.atZone(c.zone).toLocalDate(); val r = Hijri.currentOrNextRamadan(today, hijriOffset)
            // From the evening before 1 Ramadan, the first suhoor counts.
            for (d in listOf(today, today.plusDays(1))) {
                val n = r.dayOf(d) ?: continue
                if (n == 1 && d != today && now < (PrayerService.times(c, today)?.getValue(Prayer.Maghrib) ?: now)) continue
                val t = PrayerService.times(c, d) ?: continue
                val fajr = t.getValue(Prayer.Fajr); val maghrib = t.getValue(Prayer.Maghrib)
                if (fajr > now) return Fasting(false, fajr, n, maghrib)
                if (maghrib > now) return Fasting(true, maghrib, n, fajr)
            }
            return null
        }
    }
}
