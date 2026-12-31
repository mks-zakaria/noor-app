package com.zakaria.noor.core

import com.batoulapps.adhan2.CalculationMethod
import com.batoulapps.adhan2.CalculationParameters
import com.batoulapps.adhan2.Coordinates
import com.batoulapps.adhan2.HighLatitudeRule
import com.batoulapps.adhan2.Madhab
import com.batoulapps.adhan2.PrayerAdjustments
import com.batoulapps.adhan2.PrayerTimes
import com.batoulapps.adhan2.Qibla
import com.batoulapps.adhan2.data.DateComponents
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.ExperimentalTime

enum class Prayer(val key: String, val ar: String) {
    Fajr("fajr", "الفجر"), Sunrise("sunrise", "الشروق"), Dhuhr("dhuhr", "الظهر"),
    Asr("asr", "العصر"), Maghrib("maghrib", "المغرب"), Isha("isha", "العشاء");

    /** Sunrise is shown, but it is not one of the five prayers. */
    val isPrayer get() = this != Sunrise

    companion object {
        val five = entries.filter { it.isPrayer }
        fun of(key: String?) = entries.firstOrNull { it.key == key }
    }
}

enum class Method(val key: String, val label: String, val officialMinutes: List<Int> = List(6) { 0 }) {
    MuslimWorldLeague("muslimWorldLeague", "Muslim World League"),
    Egyptian("egyptian", "Egyptian General Authority"),
    Karachi("karachi", "Univ. of Islamic Sciences, Karachi"),
    UmmAlQura("ummAlQura", "Umm al-Qura, Makkah"),
    Dubai("dubai", "Dubai"),
    Qatar("qatar", "Qatar"),
    Kuwait("kuwait", "Kuwait"),
    Moonsighting("moonsightingCommittee", "Moonsighting Committee"),
    NorthAmerica("northAmerica", "ISNA (North America)"),
    Singapore("singapore", "Singapore / Malaysia / Indonesia"),
    Turkey("turkey", "Diyanet (Turkey)"),
    Tehran("tehran", "Tehran"),
    Morocco("morocco", "Morocco (Habous)", listOf(0, 0, 5, 0, 5, 0)),
    Algeria("algeria", "Algeria"),
    Tunisia("tunisia", "Tunisia"),
    FranceUOIF("franceUOIF", "France (UOIF, 12°)"),
    France15("france15", "France (15°)"),
    Jordan("jordan", "Jordan", listOf(0, 0, 0, 0, 5, 0));

    val params: CalculationParameters
        get() = when (this) {
            MuslimWorldLeague -> CalculationMethod.MUSLIM_WORLD_LEAGUE.parameters
            Egyptian -> CalculationMethod.EGYPTIAN.parameters
            Karachi -> CalculationMethod.KARACHI.parameters
            UmmAlQura -> CalculationMethod.UMM_AL_QURA.parameters
            Dubai -> CalculationMethod.DUBAI.parameters
            Qatar -> CalculationMethod.QATAR.parameters
            Kuwait -> CalculationMethod.KUWAIT.parameters
            Moonsighting -> CalculationMethod.MOON_SIGHTING_COMMITTEE.parameters
            NorthAmerica -> CalculationMethod.NORTH_AMERICA.parameters
            Singapore -> CalculationMethod.SINGAPORE.parameters
            Turkey -> CalculationMethod.TURKEY.parameters
            Tehran -> custom(17.7, 14.0)            // Maghrib at 4.5° is added in PrayerService
            Morocco -> custom(19.0, 17.0)           // fallback only: see HabousTimes
            Algeria -> custom(18.0, 17.0)
            Tunisia -> custom(18.0, 18.0)
            FranceUOIF -> custom(12.0, 12.0)
            France15 -> custom(15.0, 15.0)
            Jordan -> custom(18.0, 18.0)
        }

    private fun custom(fajr: Double, isha: Double) =
        CalculationMethod.OTHER.parameters.copy(fajrAngle = fajr, ishaAngle = isha)

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key }

        /** The official method of a country (ISO code), and whether its Asr is Hanafi. */
        fun forCountry(code: String): Pair<Method, Boolean> = when (code.uppercase()) {
            "MA", "EH" -> Morocco to false
            "DZ" -> Algeria to false
            "TN" -> Tunisia to false
            "FR", "MC" -> FranceUOIF to false
            "SA", "YE" -> UmmAlQura to false
            "EG", "SD", "LY", "SY", "LB", "IQ", "PS" -> Egyptian to false
            "AE" -> Dubai to false
            "QA", "BH", "OM" -> Qatar to false
            "KW" -> Kuwait to false
            "JO" -> Jordan to false
            "TR" -> Turkey to false
            "IR" -> Tehran to false
            "PK", "IN", "BD", "AF" -> Karachi to true
            "SG", "MY", "ID", "BN" -> Singapore to false
            "US", "CA" -> NorthAmerica to false
            "GB", "IE" -> Moonsighting to false
            else -> MuslimWorldLeague to false
        }
    }
}

typealias DayTimes = Map<Prayer, Instant>

/** Where and how to compute: everything besides the date. */
data class PrayerConfig(
    val lat: Double, val lng: Double, val method: Method, val hanafi: Boolean = false,
    val offsets: List<Int> = List(6) { 0 }, val zone: ZoneId = ZoneId.systemDefault(),
)

@OptIn(ExperimentalTime::class)
object PrayerService {
    // Screens, alarms and widgets ask for the same few days again and again.
    private val known = object : LinkedHashMap<Pair<PrayerConfig, LocalDate>, DayTimes>(64, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<Pair<PrayerConfig, LocalDate>, DayTimes>) = size > 64
    }
    fun times(c: PrayerConfig, date: LocalDate): DayTimes? {
        val key = c to date
        synchronized(known) { known[key] }?.let { return it }
        return calculate(c, date)?.also { synchronized(known) { known[key] = it } }
    }

    private fun calculate(c: PrayerConfig, date: LocalDate): DayTimes? {
        if (c.method == Method.Morocco && HabousTimes.cities.isNotEmpty()) {
            val offset = c.zone.rules.getOffset(date.atTime(12, 0).atZone(c.zone).toInstant()).totalSeconds / 60
            val t = HabousTimes.times(HabousTimes.nearestCity(c.lat, c.lng), c.lat, c.lng, date, offset)
            if (t != null) return Prayer.entries.mapIndexed { i, p -> p to t[i].plusSeconds(c.offsets[i] * 60L) }.toMap()
        }
        return general(c, date)
    }

    /** The adhan library, for every method except Morocco's own calculation. */
    fun general(c: PrayerConfig, date: LocalDate): DayTimes? = runCatching {
        val o = c.offsets.zip(c.method.officialMinutes) { a, b -> a + b }
        val params = c.method.params.copy(
            madhab = if (c.hanafi) Madhab.HANAFI else Madhab.SHAFI,
            // As api.aladhan.com does: only matters where twilight never reaches the angle (Europe in summer).
            highLatitudeRule = HighLatitudeRule.TWILIGHT_ANGLE,
            prayerAdjustments = PrayerAdjustments(o[0], o[1], o[2], o[3], o[4], o[5]),
        )
        val t = PrayerTimes(Coordinates(c.lat, c.lng), DateComponents(date.year, date.monthValue, date.dayOfMonth), params)
        val at = listOf(t.fajr, t.sunrise, t.dhuhr, t.asr, t.maghrib, t.isha).map { Instant.ofEpochSecond(it.epochSeconds) }.toMutableList()
        if (c.method == Method.Tehran) {
            Solar.atAltitude(date.year, date.monthValue, date.dayOfMonth, c.lat, c.lng, -4.5, true)?.let {
                at[4] = date.atStartOfDay(ZoneId.of("UTC")).toInstant().plusSeconds((Math.round(it) + o[4]) * 60)
            }
        }
        Prayer.entries.mapIndexed { i, p -> p to at[i] }.toMap()
    }.getOrNull()

    /** The next prayer: today's, or tomorrow's Fajr. */
    fun next(c: PrayerConfig, now: Instant): Pair<Prayer, Instant>? {
        val today = now.atZone(c.zone).toLocalDate()
        times(c, today)?.let { t -> Prayer.five.firstOrNull { t.getValue(it) > now }?.let { return it to t.getValue(it) } }
        return times(c, today.plusDays(1))?.let { Prayer.Fajr to it.getValue(Prayer.Fajr) }
    }

    /** Degrees clockwise from true north toward the Kaaba. */
    fun qibla(lat: Double, lng: Double): Double = Qibla(Coordinates(lat, lng)).direction
}
