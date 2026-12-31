package com.zakaria.noor

import com.zakaria.noor.core.Hijri
import com.zakaria.noor.core.Khatmah
import com.zakaria.noor.core.Method
import com.zakaria.noor.core.Prayer
import com.zakaria.noor.core.PrayerConfig
import com.zakaria.noor.data.*
import com.zakaria.noor.notify.AlertPlanner
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class LogicTest {
    private val riyadh = PrayerConfig(24.7136, 46.6753, Method.of("UmmAlQura") ?: Method.MuslimWorldLeague, false, List(6) { 0 }, zone = ZoneId.of("Asia/Riyadh"))
    private fun alerts(day: String, s: Settings = Settings(notifications = true), days: Int = 1) =
        AlertPlanner.plan(s, riyadh, "en", LocalDate.parse(day).atStartOfDay(riyadh.zone).toInstant(), days) { it }

    @Test fun hijriDatesAndRamadan() {
        assertEquals(Hijri.Day(1446, 9, 1), Hijri.of(LocalDate.parse("2025-03-01"), 0))
        val r = Hijri.currentOrNextRamadan(LocalDate.parse("2025-01-10"), 0)
        assertEquals(LocalDate.parse("2025-03-01"), r.start); assertEquals(29, r.days)
        // Morocco started a day later: offset -1.
        assertEquals(LocalDate.parse("2025-03-02"), Hijri.ramadan(1446, -1).start)
        assertEquals(1447, Hijri.currentOrNextRamadan(LocalDate.parse("2025-04-05"), 0).year)
    }

    @Test fun anOrdinaryDayHasFivePrayersAndTwoAdkar() {
        val a = alerts("2025-01-10")
        assertEquals(7, a.size); assertEquals(Prayer.five, a.mapNotNull { it.prayer })
        assertEquals(a.sortedBy { it.at }, a); assertTrue(a.none { "iftar" in it.title })
    }

    @Test fun ramadanAddsSuhoorIftarAndQadr() {
        val a = alerts("2025-03-20")                                   // day 20
        assertEquals(9, a.size)
        assertEquals("notif.iftarTitle", a.first { it.prayer == Prayer.Maghrib }.title)
        assertEquals(1800, a.first { it.prayer == Prayer.Fajr }.at.epochSecond - a.first { it.id.startsWith("suhoor") }.at.epochSecond)
        assertTrue(a.any { it.id.startsWith("qadr") }); assertTrue(alerts("2025-03-21").none { it.id.startsWith("qadr") })
    }

    @Test fun switchesAreRespected() {
        assertTrue(alerts("2025-01-10", Settings()).isEmpty())
        assertEquals(listOf(Prayer.Isha), alerts("2025-01-10", Settings(notifications = true, adkarReminders = false, enabledPrayers = setOf("isha"))).map { it.prayer })
        assertEquals(21, alerts("2025-01-10", days = 3).size)
    }

    @Test fun missedPrayerMovesTheQadaBalance() {
        var w = Worship().with("2025-01-10", "asr", "missed")
        assertEquals(1, w.qada["asr"])
        w = w.with("2025-01-10", "asr", "missed"); assertEquals(1, w.qada["asr"])
        w = w.with("2025-01-10", "asr", "late"); assertEquals(0, w.qada["asr"])
        w = w.with("2025-01-10", "asr", null); assertTrue(w.log.isEmpty())
    }

    @Test fun streakSurvivesTheDayInProgress() {
        var w = Worship(); val today = LocalDate.parse("2025-01-10")
        for (d in 1..3) for (p in Prayer.five) w = w.with(today.minusDays(d.toLong()).toString(), p.key, "onTime")
        assertEquals(3, w.streak(today))
        w = w.with(today.minusDays(2).toString(), "fajr", "missed"); assertEquals(1, w.streak(today))
    }

    @Test fun tasbihChainsAfterPrayer() {
        var z = Tasbih()
        repeat(33) { z = z.tapped("d1") }; assertEquals("alhamdulillah", z.preset); assertEquals(0, z.count)
        repeat(33) { z = z.tapped("d1") }; assertEquals("allahuakbar", z.preset)
        repeat(34) { z = z.tapped("d1") }; assertEquals(3, z.rounds); assertEquals(100, z.today)
        z = z.tapped("d2"); assertEquals(1, z.today); assertEquals(0, z.rounds); assertEquals(101, z.lifetime)
    }

    @Test fun plainArabicMatchesUthmaniScript() {
        assertEquals("الرحمن", Content.plain("ٱلرَّحْمَٰنِ")); assertEquals("misericorde", Content.fold("Miséricorde"))
    }

    @Test fun khatmahSharesThePagesAndKeepsTodayFixed() {
        val d = LocalDate.parse("2025-01-01"); var k = Khatmah().begin(d, d.plusDays(29))
        assertEquals(1..21, k.today(d))
        k = k.setRead(5, d); assertEquals(1..21, k.today(d)); assertFalse(k.todayDone(d))
        k = k.markToday(d); assertTrue(k.todayDone(d)); assertEquals(21, k.plan!!.read)
        assertEquals(22..42, k.today(d.plusDays(1))); assertEquals(0, k.ahead(d.plusDays(1))); assertEquals(-20, k.ahead(d.plusDays(2)))
        assertEquals(21, k.reached(300, d).plan!!.read); assertEquals(30, k.reached(30, d).plan!!.read)
        var x = d; while (!k.finished) { k = k.markToday(x); x = x.plusDays(1) }
        assertEquals(d.plusDays(30), x); assertEquals(1, k.completions.size); assertNull(k.today(x))
    }

    @Test fun ramadanKhatmahWaitsAndReminds() {
        val d = LocalDate.parse("2025-01-10"); val r = Hijri.currentOrNextRamadan(d, 0)
        val k = Khatmah(reminder = 21 * 60).begin(d, r.start.plusDays(28), r.start, true)
        assertNull(k.today(d)); assertEquals(1..21, k.today(r.start))
        fun n(day: LocalDate) = AlertPlanner.plan(Settings(notifications = true), riyadh, "en", day.atStartOfDay(riyadh.zone).toInstant(), 1, k) { it }.count { it.id.startsWith("khatmah") }
        assertEquals(0, n(d)); assertEquals(1, n(r.start))
    }

    @Test fun fastsCycle() {
        var l = RamadanLog(); val seen = (1..4).map { l.next(1448, 3).also { v -> l = l.with(1448, 3, v) } }
        assertEquals(listOf("fasted", "missed", "excused", null), seen)
    }

    @Test fun fastingEventsFollowTheDay() {
        fun at(day: String, h: Int) = LocalDate.parse(day).atTime(h, 0).atZone(riyadh.zone).toInstant()
        assertNull(com.zakaria.noor.core.Fasting.next(at("2025-02-28", 12), riyadh, 0))
        com.zakaria.noor.core.Fasting.next(at("2025-02-28", 21), riyadh, 0)!!.let { assertFalse(it.iftar); assertEquals(1, it.day) }
        com.zakaria.noor.core.Fasting.next(at("2025-03-10", 12), riyadh, 0)!!.let { assertTrue(it.iftar); assertEquals(10, it.day); assertTrue(it.other < it.at) }
        assertNull(com.zakaria.noor.core.Fasting.next(at("2025-03-29", 21), riyadh, 0))
    }

    @Test fun ratingWaitsForRealUse() {
        val d = LocalDate.parse("2025-01-01"); var u = Usage(); for (i in 0L..3L) u = u.opened(d.plusDays(i))
        assertFalse(u.showsRate(d.plusDays(3))); assertTrue(u.showsRate(d.plusDays(7))); assertFalse(u.copy(rateDone = true).showsRate(d.plusDays(9)))
        assertFalse(Usage().opened(d).showsRate(d.plusDays(20)))
    }

    @Test fun mapLineLeavesAtTheQiblaBearing() {
        val p = com.zakaria.noor.ui.greatCircle(33.5731, -7.5898, 21.422487, 39.826206)
        assertEquals(33.5731, p.first().first, 1e-6); assertEquals(39.826206, p.last().second, 1e-6)
        assertEquals(com.zakaria.noor.core.PrayerService.qibla(33.5731, -7.5898), com.zakaria.noor.core.PrayerService.qibla(p[1].first, p[1].second), 0.6)
    }
}
