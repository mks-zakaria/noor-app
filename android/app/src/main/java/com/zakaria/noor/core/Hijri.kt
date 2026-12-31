package com.zakaria.noor.core

import java.time.LocalDate
import java.time.chrono.HijrahChronology
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit

/** Umm al-Qura dates, corrected by the user's day offset (moon sighting differs by country). */
object Hijri {
    data class Day(val year: Int, val month: Int, val day: Int)
    /** One Ramadan: Gregorian first day, and 29 or 30 days. */
    data class Ramadan(val year: Int, val start: LocalDate, val days: Int) {
        fun dayOf(date: LocalDate): Int? = (ChronoUnit.DAYS.between(start, date).toInt() + 1).takeIf { it in 1..days }
    }

    fun of(date: LocalDate, offset: Int): Day = HijrahDate.from(date.plusDays(offset.toLong())).let {
        Day(it.get(ChronoField.YEAR), it.get(ChronoField.MONTH_OF_YEAR), it.get(ChronoField.DAY_OF_MONTH))
    }

    fun ramadan(year: Int, offset: Int): Ramadan {
        val first = HijrahChronology.INSTANCE.date(year, 9, 1)
        return Ramadan(year, LocalDate.from(first).minusDays(offset.toLong()), first.lengthOfMonth())
    }

    fun currentOrNextRamadan(date: LocalDate, offset: Int): Ramadan =
        of(date, offset).let { ramadan(if (it.month > 9) it.year + 1 else it.year, offset) }

    private val months = mapOf(
        // The names used in Morocco and the Maghreb.
        "ar" to listOf("محرم", "صفر", "ربيع الأول", "ربيع الثاني", "جمادى الأولى", "جمادى الثانية", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"),
        "fr" to listOf("mouharram", "safar", "rabia al awal", "rabia ath-thani", "joumada al oula", "joumada ath-thania", "rajab", "chaabane", "ramadan", "chawwal", "dhou al qi`da", "dhou al-hijja"),
        "en" to listOf("Muharram", "Safar", "Rabiʻ I", "Rabiʻ II", "Jumada I", "Jumada II", "Rajab", "Shaʻban", "Ramadan", "Shawwal", "Dhuʻl-Qiʻdah", "Dhuʻl-Hijjah"),
    )

    fun label(date: LocalDate, offset: Int, lang: String): String {
        val h = of(date, offset)
        val month = (months[lang] ?: months.getValue("en"))[h.month - 1]
        return if (lang == "ar") "\u200F${h.day} $month، ${h.year} هـ" else "${h.day} $month, ${h.year} AH"
    }
}
