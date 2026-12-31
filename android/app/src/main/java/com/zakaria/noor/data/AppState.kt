package com.zakaria.noor.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zakaria.noor.core.Khatmah
import com.zakaria.noor.core.Method
import com.zakaria.noor.core.Prayer
import com.zakaria.noor.core.PrayerConfig
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.Locale

@Serializable
data class Settings(
    val language: String = "system", val theme: String = "system",
    val method: String = Method.MuslimWorldLeague.key, val hanafi: Boolean = false, val methodAuto: Boolean = true,
    val offsets: List<Int> = List(6) { 0 }, val hour12: Boolean = false, val hijriOffset: Int = 0,
    val notifications: Boolean = false, val adhanSound: Boolean = true,
    val enabledPrayers: Set<String> = Prayer.five.map { it.key }.toSet(), val adkarReminders: Boolean = true,
    val suhoorReminder: Boolean = true, val suhoorLead: Int = 30, val iftarAlert: Boolean = true, val qadrReminders: Boolean = true,
    val quranScale: Float = 1f, val imsak: Int = 10,
    val verseDisplay: String = "both", val countdown: Boolean = false,
    val scrollSpeed: Int = 2, val shareStyle: String = "emerald",
)
@Serializable data class Place(val lat: Double, val lng: Double, val name: String = "", val country: String = "")
@Serializable data class Bookmark(val surah: Int, val ayah: Int)
/** [log]: "yyyy-MM-dd" → prayer → "onTime" | "late" | "missed". */
@Serializable data class Worship(val log: Map<String, Map<String, String>> = emptyMap(), val qada: Map<String, Int> = emptyMap(), val fasts: Int = 0)
@Serializable data class Reading(val bookmarks: List<Bookmark> = emptyList(), val lastRead: Bookmark? = null, val favourites: List<String> = emptyList(), val adkarDone: Int = 0)
@Serializable data class Tasbih(val preset: String = "subhanallah", val count: Int = 0, val day: String = "", val today: Int = 0, val lifetime: Int = 0, val rounds: Int = 0)

/** Per Hijri year. [fasts]: "1448" → "day" → "fasted" | "missed" | "excused". */
@Serializable data class RamadanLog(val fasts: Map<String, Map<String, String>> = emptyMap(), val taraweeh: Map<String, Set<Int>> = emptyMap(), val shawwal: Map<String, Int> = emptyMap()) {
    fun next(year: Int, day: Int): String? = when (fasts["$year"]?.get("$day")) { null -> "fasted"; "fasted" -> "missed"; "missed" -> "excused"; else -> null }
    fun with(year: Int, day: Int, status: String?): RamadanLog {
        val d = fasts["$year"].orEmpty()
        return copy(fasts = fasts + ("$year" to if (status == null) d - "$day" else d + ("$day" to status)))
    }
}
/** When the app was used: decides the daily felicitation and the one-time rating card. */
@Serializable data class Usage(val days: Set<String> = emptySet(), val first: String = "", val rateDone: Boolean = false, val celebrated: String = "", val remindedUntil: Long = 0) {
    fun opened(today: LocalDate) = copy(first = first.ifEmpty { "$today" }, days = (days + "$today").toList().takeLast(30).toSet())
    /** After four separate days of use and a week since the first. */
    fun showsRate(today: LocalDate) = !rateDone && days.size >= 4 && first.isNotEmpty() && !today.isBefore(LocalDate.parse(first).plusDays(7))
}
/** The daily checklist: what was ticked on [day]. Prayer rows live in the prayer log instead. */
@Serializable data class Wird(val day: String = "", val done: Set<String> = emptySet())

data class Preset(val id: String, val arabic: String, val translit: String, val en: String, val fr: String, val target: Int, val next: String?, val reference: String) {
    fun meaning(lang: String) = if (lang == "fr") fr else en
    companion object {
        val all = listOf(
            Preset("subhanallah", "سُبْحَانَ اللَّهِ", "Subḥān Allāh", "Glory be to Allah", "Gloire à Allah", 33, "alhamdulillah", "Muslim 597"),
            Preset("alhamdulillah", "الْحَمْدُ لِلَّهِ", "Al-ḥamdu lillāh", "All praise is for Allah", "Louange à Allah", 33, "allahuakbar", "Muslim 597"),
            Preset("allahuakbar", "اللَّهُ أَكْبَرُ", "Allāhu akbar", "Allah is the Greatest", "Allah est le plus Grand", 34, null, "Muslim 596"),
            Preset("istighfar", "أَسْتَغْفِرُ اللَّهَ", "Astaghfiru llāh", "I seek Allah's forgiveness", "Je demande pardon à Allah", 100, null, "Muslim 2702"),
            Preset("salawat", "اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ", "Allāhumma ṣalli ʿalā Muḥammad", "O Allah, send blessings upon Muhammad", "Ô Allah, prie sur Muhammad", 100, null, "Muslim 408"),
            Preset("tahlil", "لَا إِلَٰهَ إِلَّا اللَّهُ", "Lā ilāha illā llāh", "There is no god but Allah", "Il n'y a de divinité qu'Allah", 100, null, "al-Bukhari 3293, Muslim 2691"),
            Preset("subhanallahwabihamdihi", "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ", "Subḥān Allāhi wa bi-ḥamdih", "Glory and praise be to Allah", "Gloire et louange à Allah", 100, null, "al-Bukhari 6405, Muslim 2691"),
            Preset("free", "ذِكْر", "Dhikr", "Free count", "Compteur libre", 0, null, ""),
        )
        fun of(id: String) = all.firstOrNull { it.id == id } ?: all[0]
    }
}

/** Counts one dhikr; at the target the round is counted and the next preset of the after-prayer set starts. */
fun Tasbih.tapped(today: String): Tasbih {
    val s = rolled(today)
    val p = Preset.of(s.preset)
    val n = s.copy(count = s.count + 1, today = s.today + 1, lifetime = s.lifetime + 1)
    return if (p.target > 0 && n.count >= p.target) n.copy(count = 0, rounds = n.rounds + 1, preset = p.next ?: p.id) else n
}
fun Tasbih.rolled(today: String) = if (day == today) this else copy(day = today, today = 0, rounds = 0)

/** Sets or clears a prayer's status. "missed" adds one to the Qada balance; leaving it takes that one back. */
fun Worship.with(day: String, prayer: String, status: String?): Worship {
    val old = log[day]?.get(prayer)
    if (old == status) return this
    val d = log[day].orEmpty().let { if (status == null) it - prayer else it + (prayer to status) }
    var w = copy(log = if (d.isEmpty()) log - day else log + (day to d))
    if (old == "missed") w = w.withQada(prayer, -1)
    if (status == "missed") w = w.withQada(prayer, 1)
    return w
}
fun Worship.withQada(prayer: String, by: Int) = copy(qada = qada + (prayer to maxOf(0, (qada[prayer] ?: 0) + by)))
fun Worship.prayed(day: LocalDate) = log[day.toString()].orEmpty().count { it.value != "missed" }
/** Days in a row with all five prayers, ending today, or yesterday while today is in progress. */
fun Worship.streak(today: LocalDate): Int {
    var d = if (prayed(today) < 5) today.minusDays(1) else today
    var n = 0
    while (prayed(d) == 5) { n++; d = d.minusDays(1) }
    return n
}

/** Everything the user has chosen or done, saved as JSON in the app's private preferences. Reads redraw Compose. */
class AppState(context: Context) {
    private val prefs = context.getSharedPreferences("noor", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private inline fun <reified T> load(key: String): T? =
        prefs.getString(key, null)?.let { runCatching { json.decodeFromString<T>(it) }.getOrNull() }
    private inline fun <reified T> save(key: String, v: T) = prefs.edit().putString(key, json.encodeToString(v)).apply()

    private var _settings by mutableStateOf(load<Settings>("settings") ?: Settings())
    var settings get() = _settings; set(v) { _settings = v; save("settings", v) }
    private var _place by mutableStateOf(load<Place>("place"))
    var place get() = _place; set(v) { _place = v; save("place", v); v?.let { applyCountry(it.country) } }
    private var _worship by mutableStateOf(load<Worship>("worship") ?: Worship())
    var worship get() = _worship; set(v) { _worship = v; save("worship", v) }
    private var _reading by mutableStateOf(load<Reading>("reading") ?: Reading())
    var reading get() = _reading; set(v) { _reading = v; save("reading", v) }
    private var _tasbih by mutableStateOf(load<Tasbih>("tasbih") ?: Tasbih())
    var tasbih get() = _tasbih; set(v) { _tasbih = v; save("tasbih", v) }

    private var _khatmah by mutableStateOf(load<Khatmah>("khatmah") ?: Khatmah())
    var khatmah get() = _khatmah; set(v) { _khatmah = v; save("khatmah", v) }
    private var _ramadan by mutableStateOf(load<RamadanLog>("ramadan") ?: RamadanLog())
    var ramadan get() = _ramadan; set(v) { _ramadan = v; save("ramadan", v) }
    private var _usage by mutableStateOf(load<Usage>("usage") ?: Usage())
    var usage get() = _usage; set(v) { _usage = v; save("usage", v) }
    private var _wird by mutableStateOf(load<Wird>("wird") ?: Wird())
    var wird get() = _wird; set(v) { _wird = v; save("wird", v) }

    /** Call when the app comes to the front. Returns the adkar total once a day, to celebrate it. */
    fun opened(now: java.time.LocalDateTime = java.time.LocalDateTime.now()): Int? {
        val zone = java.time.ZoneId.systemDefault(); val today = now.toLocalDate(); val ms = now.atZone(zone).toInstant().toEpochMilli()
        var u = usage.opened(today)
        // Each adkar reminder that rang since the last visit counts, as on iOS.
        if (u.remindedUntil > 0 && settings.notifications && settings.adkarReminders) {
            val from = java.time.Instant.ofEpochMilli(u.remindedUntil).atZone(zone).toLocalDateTime()
            val rang = generateSequence(from.toLocalDate()) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.sumOf { d -> listOf(7, 19).count { d.atTime(it, 0).let { t -> t > from && t <= now } } }
            if (rang > 0) reading = reading.copy(adkarDone = reading.adkarDone + rang)
        }
        val show = reading.adkarDone > 0 && u.celebrated != "$today"
        u = u.copy(remindedUntil = ms, celebrated = if (show) "$today" else u.celebrated)
        usage = u
        return if (show) reading.adkarDone else null
    }

    /** Moves a fast to its next status; a missed one is owed, so it changes the Qada balance. */
    fun cycleFast(year: Int, day: Int) {
        val old = ramadan.fasts["$year"]?.get("$day"); val new = ramadan.next(year, day)
        ramadan = ramadan.with(year, day, new)
        val by = (if (new == "missed") 1 else 0) - (if (old == "missed") 1 else 0)
        if (by != 0) worship = worship.copy(fasts = maxOf(0, worship.fasts + by))
    }

    val lang: String
        get() = settings.language.takeIf { it != "system" }
            ?: Locale.getDefault().language.takeIf { it == "ar" || it == "fr" } ?: "en"

    val method get() = Method.of(settings.method) ?: Method.MuslimWorldLeague
    val config: PrayerConfig? get() = place?.let { PrayerConfig(it.lat, it.lng, method, settings.hanafi, settings.offsets) }

    /** While Automatic is on, follow the official method of the country the user is in. */
    fun applyCountry(code: String) {
        if (!settings.methodAuto || code.isEmpty()) return
        val (m, hanafi) = Method.forCountry(code)
        if (m.key != settings.method || hanafi != settings.hanafi) settings = settings.copy(method = m.key, hanafi = hanafi)
    }
}
