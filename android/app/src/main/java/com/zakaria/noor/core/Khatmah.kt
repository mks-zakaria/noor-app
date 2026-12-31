package com.zakaria.noor.core

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A plan to read the 604 pages between two days, both included. Dates are "yyyy-MM-dd". */
@Serializable
data class Plan(val start: String, val end: String, val read: Int, val ramadan: Boolean, val dayStartRead: Int, val day: String)
/** [reminder]: minutes after midnight, or null. */
@Serializable
data class Khatmah(val plan: Plan? = null, val completions: List<String> = emptyList(), val reminder: Int? = null) {
    private fun days(a: LocalDate, b: LocalDate) = ChronoUnit.DAYS.between(a, b).toInt()
    private fun Plan.first() = LocalDate.parse(start)
    private fun Plan.last() = LocalDate.parse(end)

    /** Fixes the start of today's portion the first time the plan is used each day. */
    fun rolled(today: LocalDate): Khatmah =
        if (plan == null || plan.day == "$today") this else copy(plan = plan.copy(day = "$today", dayStartRead = plan.read))

    fun begin(today: LocalDate, end: LocalDate, start: LocalDate = today, ramadan: Boolean = false): Khatmah {
        val s = maxOf(start, today)
        return copy(plan = Plan("$s", "${maxOf(s, end)}", 0, ramadan, 0, "$today"))
    }

    val finished get() = (plan?.read ?: 0) >= PAGES
    fun daysUntilStart(today: LocalDate) = plan?.let { maxOf(0, days(today, it.first())) } ?: 0
    fun daysLeft(today: LocalDate) = plan?.let { maxOf(1, days(maxOf(today, it.first()), it.last()) + 1) } ?: 0

    /** Today's pages, first to last; null when there is no plan, it is finished, or it has not begun. */
    fun today(today: LocalDate): IntRange? {
        val p = rolled(today).plan ?: return null
        if (p.read >= PAGES || daysUntilStart(today) > 0) return null
        val left = PAGES - p.dayStartRead; val n = daysLeft(today)
        return p.dayStartRead + 1..minOf(PAGES, p.dayStartRead + (left + n - 1) / n)
    }
    fun todayDone(today: LocalDate) = today(today)?.let { plan!!.read >= it.last } ?: false

    /** Pages ahead (+) or behind (−) an even schedule, up to the end of yesterday. */
    fun ahead(today: LocalDate): Int {
        val p = plan ?: return 0
        val total = days(p.first(), p.last()) + 1; val gone = maxOf(0, days(p.first(), today))
        return p.read - minOf(PAGES, (PAGES * gone + total - 1) / total)
    }

    fun setRead(pages: Int, today: LocalDate): Khatmah {
        val k = rolled(today); val p = k.plan ?: return this; val n = pages.coerceIn(0, PAGES)
        val done = n == PAGES && p.read < PAGES && completions.lastOrNull() != "$today"
        return k.copy(plan = p.copy(read = n, dayStartRead = minOf(p.dayStartRead, n)), completions = if (done) completions + "$today" else completions)
    }
    fun markToday(today: LocalDate): Khatmah = today(today)?.let { setRead(maxOf(plan!!.read, it.last), today) } ?: this

    /** From the reader. Counts only reading that continues the plan, so browsing a far surah does not move it. */
    fun reached(pages: Int, today: LocalDate): Khatmah {
        val p = plan ?: return this
        return if (daysUntilStart(today) == 0 && pages > p.read && pages <= p.read + 40) setRead(pages, today) else this
    }
    companion object { const val PAGES = 604 }
}
