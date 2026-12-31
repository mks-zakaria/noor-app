package com.zakaria.noor.data

import android.content.res.AssetManager
import com.zakaria.noor.core.HabousTimes
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A text in the three app languages: "en", "fr", "ar". */
typealias L3 = Map<String, String>
fun L3.get3(lang: String): String = get(lang) ?: get("en") ?: ""

@Serializable
data class Dhikr(val id: String, val arabic: String, val translit: String, val en: String, val fr: String, val count: Int, val reference: String) {
    /** Empty in Arabic: the dhikr is already Arabic. */
    fun meaning(lang: String) = when (lang) { "ar" -> ""; "fr" -> fr; else -> en }
}
@Serializable data class AdkarCategory(val key: String, val title: L3, val subtitle: L3, val items: List<Dhikr>)
@Serializable data class HisnChapter(val id: String, val number: Int, val title: L3, val items: List<Dhikr>)
@Serializable data class HisnSection(val id: String, val icon: String, val title: L3, val subtitle: L3, val chapters: List<HisnChapter>)
@Serializable data class GuideStep(val title: L3, val body: L3, val arabic: String, val translit: String)
@Serializable data class Guide(val id: String, val section: String, val icon: String, val title: L3, val summary: L3, val steps: List<GuideStep>)
@Serializable data class Surah(val n: Int, val ar: String, val name: String, val en: String, val fr: String, val ayahs: Int, val meccan: Boolean) {
    fun title(lang: String) = if (lang == "ar") ar else name
    fun meaning(lang: String) = if (lang == "fr") fr else en
}
data class AyahMeta(val surah: Int, val ayah: Int, val juz: Int, val page: Int)
@Serializable data class Verse(val surah: Int, val ayah: Int, val name: String, val arabic: String, val english: String)
data class AyahHit(val surah: Int, val ayah: Int, val text: String)

/** The texts bundled in assets. Exported from the iOS app by `tools/export_texts.swift`; do not edit by hand. */
class Content(private val assets: AssetManager) {
    private val json = Json { ignoreUnknownKeys = true }
    private fun read(name: String) = assets.open(name).bufferedReader().use { it.readText() }

    val strings: Map<String, L3> = json.decodeFromString(read("strings.json"))
    val surahs: List<Surah> = json.decodeFromString(read("surahs.json"))
    /** Short hopeful verses for the home-screen widget. */
    val verses: List<Verse> by lazy { json.decodeFromString(read("verses.json")) }
    val adkar: List<AdkarCategory> by lazy { json.decodeFromString(read("adkar.json")) }
    val hisn: List<HisnSection> by lazy { json.decodeFromString(read("hisn.json")) }
    val ramadanDuas: List<Dhikr> by lazy { json.decodeFromString(read("ramadan-duas.json")) }
    val guides: List<Guide> by lazy { json.decodeFromString(read("guides.json")) }
    private val allDhikr by lazy {
        (adkar.flatMap { it.items } + hisn.flatMap { s -> s.chapters.flatMap { it.items } } + ramadanDuas).associateBy { it.id }
    }
    fun dhikr(id: String) = allDhikr[id]

    init { HabousTimes.load(read("habous-cities.json")) }

    fun t(key: String, lang: String): String = (androidTexts[key] ?: strings[key])?.get3(lang) ?: key

    // ---- Quran ----

    private val quran = mutableMapOf<String, List<List<String>>>()
    /** Texts of every surah in "ar", "en" or "fr". Large: call off the main thread the first time. */
    @Synchronized fun quran(lang: String): List<List<String>> = quran.getOrPut(lang) { json.decodeFromString(read("quran-$lang.json")) }
    val meta: List<AyahMeta> by lazy {
        json.decodeFromString<List<List<Int>>>(read("quran-meta.json")).map { AyahMeta(it[0], it[1], it[2], it[3]) }
    }
    private val surahStart by lazy { surahs.runningFold(0) { n, s -> n + s.ayahs } }
    /** Place of an ayah in [meta]. */
    fun index(surah: Int, ayah: Int) = surahStart[surah - 1] + ayah - 1
    fun page(surah: Int, ayah: Int) = meta[index(surah, ayah)].page
    /** First ayah of each juz. */
    val juzStart by lazy { (1..30).map { j -> meta.first { it.juz == j } } }
    /** Reads the larger files ahead, in the background, so that no screen has to wait for them. */
    fun warm(lang: String) { adkar; hisn; ramadanDuas; guides; meta; juzStart; dhikr(""); quran("ar"); if (lang != "ar") quran(lang) }
    private val plainArabic by lazy { quran("ar").map { s -> s.map(::plain) } }

    /** Arabic queries ignore vowels and hamza spelling; others search the translation, ignoring case and accents. */
    fun search(query: String, lang: String, limit: Int = 100): List<AyahHit> {
        val q = query.trim()
        if (q.length < 3) return emptyList()
        val arabic = hasArabic(q)
        val shown = quran(if (arabic) "ar" else if (lang == "fr") "fr" else "en")
        val needle = if (arabic) plain(q) else fold(q)
        val hits = mutableListOf<AyahHit>()
        for (s in shown.indices) for (a in shown[s].indices) {
            val text = if (arabic) plainArabic[s][a] else fold(shown[s][a])
            if (needle in text) { hits += AyahHit(s + 1, a + 1, shown[s][a]); if (hits.size >= limit) return hits }
        }
        return hits
    }

    companion object {
        private fun l3(en: String, fr: String, ar: String): L3 = mapOf("en" to en, "fr" to fr, "ar" to ar)
        /** Replaces iOS texts that name features Android does not have. */
        private val androidTexts = mapOf(
            "net.offline" to l3("No internet connection. Check it and try again.", "Pas de connexion internet. Vérifiez-la et réessayez.", "لا يوجد اتصال بالإنترنت. تحقق منه وحاول مجددًا."),
            "settings.liveActivityFooter" to l3("Shows the next prayer (suhoor and iftar in Ramadan) as a quiet notification that counts down.",
                "Affiche la prochaine prière (suhur et iftar pendant le Ramadan) dans une notification discrète avec compte à rebours.",
                "يعرض الصلاة القادمة (والسحور والإفطار في رمضان) في إشعار هادئ مع عدّ تنازلي."),
            "settings.widget" to l3("Home screen widgets", "Widgets d'écran d'accueil", "ودجات الشاشة الرئيسية"),
            "settings.widget.footer" to l3("Tap a widget to add it to your home screen. The verse changes through the day.",
                "Touchez un widget pour l'ajouter à l'écran d'accueil. Le verset change au fil de la journée.",
                "اضغط على ودجت لإضافته إلى الشاشة الرئيسية. تتبدل الآية خلال اليوم."),
            "widget.verseName" to l3("Verses", "Versets", "آيات"),
            "tasbih.controlsHint" to l3("Count without opening Noor: add the Tasbih widget to your home screen, or the Tasbih tile to Quick Settings.",
                "Comptez sans ouvrir Noor : ajoutez le widget Tasbih à l'écran d'accueil, ou la tuile Tasbih aux réglages rapides.",
                "سبّح دون فتح نور: أضف ودجت المسبحة إلى الشاشة الرئيسية، أو مربع المسبحة إلى الإعدادات السريعة."),
        )
        const val BISMILLAH = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"
        fun hasArabic(s: String) = s.any { it.code in 0x0600..0x06FF }
        private val accents = Regex("\\p{Mn}+")
        fun fold(s: String) = accents.replace(java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD), "").lowercase()

        /** Letters only, spelling variants folded, so "الرحمن" finds "ٱلرَّحْمَٰنِ". */
        fun plain(s: String) = buildString {
            for (c in s) when (c.code) {
                in 0x064B..0x065F, 0x0670, 0x0640, in 0x06D6..0x06ED -> {}
                0x0622, 0x0623, 0x0625, 0x0671 -> append('ا')
                0x0649, 0x0626 -> append('ي')
                0x0629 -> append('ه')
                0x0624 -> append('و')
                else -> append(c)
            }
        }
    }
}
