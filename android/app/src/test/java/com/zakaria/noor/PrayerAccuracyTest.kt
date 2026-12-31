package com.zakaria.noor

import com.zakaria.noor.core.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/** Same references as the iOS PrayerAccuracyTests: api.aladhan.com values, and the ministry's own table. */
class PrayerAccuracyTest {
    @Before fun cities() = HabousTimes.load(File("src/main/assets/habous-cities.json").readText())

    private val hm = DateTimeFormatter.ofPattern("HH:mm")
    private fun mins(s: String) = s.split(":").let { it[0].toInt() * 60 + it[1].toInt() }
    private fun diff(a: String, b: String) = abs(mins(a) - mins(b)).let { if (it > 720) 1440 - it else it }

    private fun general(lat: Double, lng: Double, tz: String, date: String, m: Method, offsets: List<Int> = List(6) { 0 }): List<String> {
        val zone = ZoneId.of(tz)
        val t = PrayerService.general(PrayerConfig(lat, lng, m, offsets = offsets, zone = zone), LocalDate.parse(date))!!
        return Prayer.entries.map { t.getValue(it).atZone(zone).format(hm) }
    }

    private fun close(got: List<String>, vararg want: String) = got.zip(want.toList()).forEachIndexed { i, (g, w) ->
        assertTrue("${Prayer.entries[i]}: got $g, official $w", diff(g, w) <= 1)
    }

    @Test fun habousOfficialTable() {
        val month = Json.parseToJsonElement(File("src/test/resources/habous-2026-11.json").readText()).jsonObject
        assertEquals(190, HabousTimes.cities.size)
        val exact = IntArray(6); var n = 0; var worst = 0
        for (v in month.getValue("villes").jsonArray) {
            val city = HabousTimes.cities.first { it.c == v.jsonObject.getValue("c").jsonPrimitive.int }
            v.jsonObject.getValue("h").jsonArray.forEachIndexed { i, row ->
                val t = HabousTimes.times(city, 0.0, 0.0, LocalDate.of(2026, 11, i + 1), 0)!!
                n++
                for (k in 0..5) {
                    val d = diff(t[k].atZone(ZoneId.of("UTC")).format(hm), row.jsonArray[k].jsonPrimitive.content)
                    if (d == 0) exact[k]++
                    worst = maxOf(worst, d)
                }
            }
        }
        println("Habous: $n city-days, exact ${exact.map { it * 100 / n }}%, worst $worst min")
        exact.forEach { assertTrue(it >= n * 0.95) }
        assertTrue(worst <= 1)
    }

    @Test fun casablancaEndToEnd() {
        val c = PrayerConfig(33.5731, -7.5898, Method.Morocco, zone = ZoneId.of("UTC"))
        val t = PrayerService.times(c, LocalDate.of(2026, 11, 22))!!
        assertEquals(listOf("05:36", "07:05", "12:22", "15:05", "17:29", "18:47"), Prayer.entries.map { t.getValue(it).atZone(c.zone).format(hm) })
        assertEquals(58, HabousTimes.nearestCity(33.5731, -7.5898)?.c)
    }

    @Test fun officialMethods() {
        close(general(36.8065, 10.1815, "Africa/Tunis", "2026-11-22", Method.Tunisia), "05:34", "07:04", "12:05", "14:47", "17:06", "18:37")
        close(general(31.9454, 35.9284, "Asia/Amman", "2026-11-22", Method.Jordan), "05:46", "07:11", "12:22", "15:15", "17:39", "18:59")
        close(general(24.7136, 46.6753, "Asia/Riyadh", "2026-11-22", Method.UmmAlQura), "04:52", "06:14", "11:39", "14:44", "17:04", "18:34")
        close(general(48.8566, 2.3522, "Europe/Paris", "2026-11-22", Method.FranceUOIF), "06:56", "08:10", "12:37", "14:43", "17:03", "18:17")
    }

    @Test fun highLatitudeSummer() {
        val paris = general(48.8566, 2.3522, "Europe/Paris", "2027-06-21", Method.MuslimWorldLeague)
        assertTrue(diff(paris[0], "03:26") <= 1 && diff(paris[5], "00:11") <= 1)
        val brussels = general(50.8503, 4.3517, "Europe/Brussels", "2027-06-21", Method.MuslimWorldLeague)
        assertTrue(diff(brussels[0], "03:14") <= 1 && diff(brussels[5], "00:07") <= 1)
    }

    @Test fun userOffsetsShiftOnlyTheirPrayer() {
        val base = general(36.8065, 10.1815, "Africa/Tunis", "2026-11-22", Method.Tunisia)
        val tuned = general(36.8065, 10.1815, "Africa/Tunis", "2026-11-22", Method.Tunisia, listOf(2, 0, 0, 0, -3, 0))
        assertEquals(mins(base[0]) + 2, mins(tuned[0])); assertEquals(mins(base[4]) - 3, mins(tuned[4]))
        assertEquals(base.slice(1..3), tuned.slice(1..3)); assertEquals(base[5], tuned[5])
    }

    @Test fun countryPicksOfficialMethod() {
        assertEquals(Method.Morocco to false, Method.forCountry("MA"))
        assertEquals(Method.UmmAlQura, Method.forCountry("sa").first)
        assertTrue(Method.forCountry("PK").second)
        assertEquals(Method.MuslimWorldLeague, Method.forCountry("ZZ").first)
    }
}
