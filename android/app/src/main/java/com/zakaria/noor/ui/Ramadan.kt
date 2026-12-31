package com.zakaria.noor.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zakaria.noor.core.Fasting
import com.zakaria.noor.core.Hijri
import com.zakaria.noor.core.Khatmah
import com.zakaria.noor.core.Prayer
import com.zakaria.noor.core.PrayerService
import com.zakaria.noor.data.Wird
import com.zakaria.noor.data.with
import com.zakaria.noor.notify.Alarms
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable fun day(d: LocalDate, pattern: String = "d MMMM"): String = d.format(DateTimeFormatter.ofPattern(pattern, Locale.forLanguageTag("${state.lang}-u-nu-latn")))
@Composable private fun Big(text: String) = Text(text, color = C.primary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
private fun Hijri.Day.isShawwal() = month == 10

/** Countdown to Ramadan; during it, to the end of suhoor or to iftar. */
@Composable
fun RamadanCard(now: Instant, onHome: Boolean) {
    val s = state; val nav = LocalNav.current; val offset = s.settings.hijriOffset
    val today = now.atZone(ZoneId.systemDefault()).toLocalDate()
    val r = remember(today, offset) { Hijri.currentOrNextRamadan(today, offset) }
    val dayOf = r.dayOf(today); val wait = ChronoUnit.DAYS.between(today, r.start).toInt()
    val shawwal = Hijri.of(today, offset).isShawwal()
    Panel(onClick = if (onHome) ({ nav.open(Screen.Ramadan) }) else null) {
        Small(when { dayOf != null -> t("ramadan.dayOf", dayOf, r.days); shawwal -> t("ramadan.shawwal"); else -> t("ramadan.titleYear", r.year) }, color = C.accent)
        val c = s.config
        when {
            dayOf != null && c == null -> Small(t("ramadan.needsLocation"))
            dayOf != null -> {
                val next = Fasting.next(now, c!!, offset)
                if (next == null) Title(t("ramadan.eidMubarak")) else {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Title(t(if (next.iftar) "ramadan.iftarIn" else "ramadan.suhoorEndsIn")); Title(clock(next.at), color = C.secondary) }
                    Countdown(next.at, color = C.primary, size = 28.sp, weight = FontWeight.Bold)
                }
            }
            shawwal -> Small(t("ramadan.shawwalShort"))
            else -> { Big(if (wait == 1) t("ramadan.startsTomorrow") else t("ramadan.inDays", wait)); Small(t("ramadan.expected", day(r.start, "EEEE d MMMM"))) }
        }
    }
}

@Composable
fun RamadanScreen() {
    val s = state; val nav = LocalNav.current; val c = content; val offset = s.settings.hijriOffset; val today = LocalDate.now()
    val r = remember(today, offset) { Hijri.currentOrNextRamadan(today, offset) }
    val dayOf = r.dayOf(today); val config = s.config
    val table = remember(r, config) { config?.let { k -> (0 until r.days).mapNotNull { i -> r.start.plusDays(i.toLong()).let { d -> PrayerService.times(k, d)?.let { d to it } } } }.orEmpty() }
    Page(t("ramadan.title")) {
        item { RamadanCard(minute(), onHome = false) }
        if (Hijri.of(today, offset).isShawwal()) item { Shawwal(r.year - 1) }
        if (dayOf != null) item { Fasts(r, dayOf) }
        item {
            if (s.khatmah.plan?.ramadan == true && s.khatmah.today(today) != null) KhatmahToday(today)
            else LinkRow(Icons.Default.AutoStories, t("ramadan.khatmah"), t("ramadan.khatmahBody"), null) { nav.open(Screen.Khatmah) }
        }
        if (dayOf != null && dayOf >= 20) item {
            Panel { Title(t("ramadan.qadr"), color = C.accent); Text(t("ramadan.qadrBody", listOf(21, 23, 25, 27, 29).firstOrNull { it > dayOf } ?: 29), color = C.text); Small("al-Bukhari 2017") }
        }
        item { SectionTitle(t("ramadan.duas")) }
        items(c.ramadanDuas) { DhikrCard(it, null) }
        item { SectionTitle(t("ramadan.timetable", r.year)) }
        if (table.isEmpty()) item { Panel { Small(t("ramadan.needsLocation")) } } else item {
            Panel(padding = 8.dp) {
                @Composable fun line(a: String, x: String, y: String, z: String, head: Boolean, on: Boolean) = Row(Modifier.fillMaxWidth().background(if (on) C.selected else C.card, RoundedCornerShape(8.dp)).padding(8.dp)) {
                    val color = if (head) C.secondary else C.text; val size = if (head) 12.sp else 14.sp
                    Text(a, Modifier.weight(1.5f), color, fontSize = size, maxLines = 1)
                    for ((v, tint) in listOf(x to color, y to color, z to if (head) color else C.primary)) Text(v, Modifier.weight(1f), tint, fontSize = size, textAlign = TextAlign.End, maxLines = 1)
                }
                line(t("ramadan.day"), t("ramadan.imsak"), t("prayer.fajr"), t("ramadan.iftar"), head = true, on = false)
                table.forEachIndexed { i, (d, times) ->
                    val fajr = times.getValue(Prayer.Fajr)
                    line("${i + 1} · ${day(d, "d MMM")}", clock(fajr.minusSeconds(s.settings.imsak * 60L)), clock(fajr), clock(times.getValue(Prayer.Maghrib)), false, d == today)
                }
            }
            Small(t("ramadan.timetableFooter", s.settings.imsak), Modifier.padding(top = 8.dp))
        }
        item { OutlinedButton({ nav.open(Screen.Settings) }, Modifier.fillMaxWidth()) { Text(t("ramadan.settings")) } }
    }
}

@Composable
private fun Fasts(r: Hijri.Ramadan, today: Int) = Panel {
    val s = state; val fasts = s.ramadan.fasts["${r.year}"].orEmpty()
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Title(t("ramadan.fasts")); Title("${fasts.values.count { it == "fasted" }}/${r.days}", color = C.primary) }
    for (week in (1..r.days).chunked(6)) Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(6.dp)) {
        for (d in week) {
            val st = fasts["$d"]; val label = "${t("ramadan.day")} $d" + (st?.let { ": " + t("fast.$it") } ?: "")
            Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (d == today) C.selected else C.background).alpha(if (d > today) 0.4f else 1f)
                .clickable(d <= today) { s.cycleFast(r.year, d) }.semantics { contentDescription = label }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$d", color = C.text, fontSize = 12.sp)
                Icon(when (st) { "fasted" -> Icons.Default.CheckCircle; "missed" -> Icons.Default.Cancel; "excused" -> Icons.Default.RemoveCircle; else -> Icons.Outlined.Circle }, null, Modifier.size(18.dp),
                    when (st) { "fasted" -> C.primary; "missed" -> C.danger; "excused" -> C.accent; else -> C.secondary })
            }
        }
        repeat(6 - week.size) { Spacer(Modifier.weight(1f)) }
    }
    Small(t("ramadan.fastsHint"), Modifier.padding(vertical = 8.dp))
    val nights = s.ramadan.taraweeh["${r.year}"].orEmpty(); val on = today in nights
    CheckRow(t("ramadan.taraweeh"), on, "${nights.size}/${r.days}") { s.ramadan = s.ramadan.copy(taraweeh = s.ramadan.taraweeh + ("${r.year}" to if (on) nights - today else nights + today)) }
}

@Composable
private fun CheckRow(label: String, on: Boolean, end: String = "", tap: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(onClick = tap).heightIn(min = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Icon(if (on) Icons.Default.CheckCircle else Icons.Outlined.Circle, null, tint = if (on) C.primary else C.secondary)
        Text(label, Modifier.weight(1f), color = C.text); if (end.isNotEmpty()) Small(end)
    }

@Composable
private fun Shawwal(year: Int) = Panel {
    val s = state; val n = s.ramadan.shawwal["$year"] ?: 0
    Title(t("ramadan.shawwal")); Small(t("ramadan.shawwalBody"))
    Row { for (i in 1..6) IconButton({ s.ramadan = s.ramadan.copy(shawwal = s.ramadan.shawwal + ("$year" to if (n >= i) i - 1 else i)) }) {
        Icon(if (n >= i) Icons.Default.CheckCircle else Icons.Outlined.Circle, "$i", tint = C.primary)
    } }
    Small("Muslim 1164")
}

@Composable
fun KhatmahToday(today: LocalDate) {
    val s = state; val nav = LocalNav.current; val c = content; val range = s.khatmah.today(today) ?: return
    val read = s.khatmah.plan?.read ?: 0; val done = s.khatmah.todayDone(today)
    val first = c.meta.first { it.page == (read + 1).coerceIn(range) }
    Panel {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Small(t("khatmah.today")); Small(t("khatmah.minutes", maxOf(2, range.count() * 2))) }
        Title(t("khatmah.pages", range.first, range.last))
        Small("${c.surahs[first.surah - 1].title(s.lang)} ${first.surah}:${first.ayah} · ${t("quran.juz")} ${first.juz}")
        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
            Button({ nav.open(Screen.SurahPage(first.surah, first.ayah)) }, Modifier.weight(1f)) { Text(t(if (done) "khatmah.readMore" else "khatmah.read")) }
            if (!done) OutlinedButton({ s.khatmah = s.khatmah.markToday(today) }) { Text(t("khatmah.markRead")) }
        }
    }
}

@Composable
fun KhatmahScreen() {
    val s = state; val app = LocalApp.current; val context = LocalContext.current; val today = LocalDate.now(); val k = s.khatmah.rolled(today); val plan = k.plan
    var setup by remember { mutableStateOf(false) }
    var position by remember { mutableStateOf<String?>(null) }
    fun set(v: Khatmah) { s.khatmah = v; Alarms.reschedule(app) }
    Page(t("khatmah.title")) {
        if (plan == null) item { Panel { Title(t("khatmah.emptyTitle")); Small(t("khatmah.emptyBody")); Spacer(Modifier.height(12.dp)); Button({ setup = true }, Modifier.fillMaxWidth()) { Text(t("khatmah.start")) } } }
        else {
            item {
                Panel {
                    Small(t(if (plan.ramadan) "khatmah.ramadanPlan" else "khatmah.plan")); Title(t("khatmah.pagesOf", plan.read, Khatmah.PAGES))
                    LinearProgressIndicator({ plan.read / 604f }, Modifier.fillMaxWidth().padding(vertical = 10.dp), trackColor = C.primarySoft, drawStopIndicator = {})
                    Small(t("khatmah.ends", day(LocalDate.parse(plan.end))))
                }
            }
            when {
                k.finished -> item { Panel { Title(t("khatmah.finished")); Button({ setup = true }) { Text(t("khatmah.startAnother")) } } }
                k.daysUntilStart(today) > 0 -> item { Panel { Title(t("khatmah.startsIn", k.daysUntilStart(today), day(LocalDate.parse(plan.start)))) } }
                else -> {
                    item { KhatmahToday(today) }
                    item { val n = k.ahead(today); Panel { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text(t(if (n >= 0) "khatmah.ahead" else "khatmah.behind", kotlin.math.abs(n)), color = if (n >= 0) C.primary else C.accent); Small(t("khatmah.daysLeft", k.daysLeft(today))) } } }
                }
            }
            item {
                Panel {
                    val at = k.reminder
                    CheckRow(t("khatmah.reminder"), at != null, at?.let { "%02d:%02d".format(Locale.ENGLISH, it / 60, it % 60) } ?: "") { set(k.copy(reminder = if (at == null) 21 * 60 else null)) }
                    if (at != null) TextButton({ TimePickerDialog(context, { _, h, m -> set(s.khatmah.copy(reminder = h * 60 + m)) }, at / 60, at % 60, true).show() }) { Text(t("khatmah.reminderTime")) }
                    if (at != null && !s.settings.notifications) Small(t("khatmah.reminderNeedsNotifications"))
                }
            }
            item { OutlinedButton({ position = "${plan.read}" }, Modifier.fillMaxWidth()) { Text(t("khatmah.setPosition")) } }
            item { TextButton({ set(k.copy(plan = null)) }, Modifier.fillMaxWidth()) { Text(t("khatmah.cancel"), color = C.danger) } }
        }
        if (k.completions.isNotEmpty()) item { Panel { Title(t("khatmah.completions", k.completions.size)); k.completions.reversed().forEach { Small(day(LocalDate.parse(it), "d MMMM yyyy")) } } }
    }
    if (setup) {
        val r = Hijri.currentOrNextRamadan(today, s.settings.hijriOffset)
        val options = listOf("ramadan" to t("khatmah.preset.ramadan", r.year)) + listOf(30, 60, 90, 365).map { "$it" to t("khatmah.preset.inDays", it, (604 + it - 1) / it) } + ("custom" to t("khatmah.preset.custom"))
        Choices(t("khatmah.start"), options, "", { setup = false }) { id ->
            when (id) {
                "ramadan" -> set(k.begin(today, r.start.plusDays(r.days - 1L), r.start, true))
                "custom" -> DatePickerDialog(context, { _, y, m, d -> set(s.khatmah.begin(today, LocalDate.of(y, m + 1, d))) }, today.year, today.monthValue - 1, today.dayOfMonth).apply { datePicker.minDate = System.currentTimeMillis() - 1000 }.show()
                else -> set(k.begin(today, today.plusDays(id.toLong() - 1)))
            }
        }
    }
    position?.let { v ->
        AlertDialog({ position = null }, { TextButton({ v.toIntOrNull()?.let { set(k.setRead(it, today)) }; position = null }) { Text(t("common.done")) } }, containerColor = C.card,
            title = { Text(t("khatmah.setPosition")) }, text = {
                OutlinedTextField(v, { position = it.filter(Char::isDigit).take(3) }, label = { Text(t("quran.page")) }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
            })
    }
}

/** The daily checklist. Its prayer rows are the prayer log itself, so nothing is ticked twice. */
@Composable
fun WirdScreen() {
    val s = state; val today = LocalDate.now().toString(); val done = if (s.wird.day == today) s.wird.done else emptySet()
    val prayers = mapOf("fajr_sunnah" to "fajr", "dhuhr" to "dhuhr", "asr" to "asr", "maghrib" to "maghrib", "isha" to "isha")
    val rows = listOf("fajr_sunnah", "morning_adkar", "quran", "dhuhr", "asr", "evening_adkar", "maghrib", "isha", "istighfar", "salawat")
    fun on(id: String) = prayers[id]?.let { p -> s.worship.log[today]?.get(p)?.let { it != "missed" } ?: false } ?: (id in done)
    val look = mapOf("fajr_sunnah" to (Icons.Default.WbTwilight to "الفجر"), "morning_adkar" to (Icons.Default.WbSunny to "أذكار الصباح"), "quran" to (Icons.Default.AutoStories to "قراءة القرآن"),
        "dhuhr" to (Icons.Default.LightMode to "الظهر"), "asr" to (Icons.Default.WbCloudy to "العصر"), "evening_adkar" to (Icons.Default.Bedtime to "أذكار المساء"),
        "maghrib" to (Icons.Default.WbTwilight to "المغرب"), "isha" to (Icons.Default.NightsStay to "العشاء"), "istighfar" to (Icons.Default.FavoriteBorder to "الاستغفار"), "salawat" to (Icons.Default.StarBorder to "الصلاة على النبي"))
    Page(t("wird.title")) {
        item {
            Panel {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Title(t("wird.today")); Title("${rows.count(::on)}/${rows.size}", color = C.primary) }
                LinearProgressIndicator({ rows.count(::on) / rows.size.toFloat() }, Modifier.fillMaxWidth().padding(top = 10.dp), trackColor = C.border, drawStopIndicator = {})
            }
        }
        item {
            Panel(padding = 8.dp) {
                rows.forEachIndexed { i, id ->
                    if (i > 0) HorizontalDivider(color = C.border)
                    Row(Modifier.fillMaxWidth().clickable {
                        val p = prayers[id]
                        if (p != null) s.worship = s.worship.with(today, p, if (on(id)) null else "onTime")
                        else s.wird = Wird(today, if (id in done) done - id else done + id)
                    }.heightIn(min = 46.dp).padding(horizontal = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        Icon(if (on(id)) Icons.Default.CheckCircle else Icons.Outlined.Circle, null, tint = if (on(id)) C.primary else C.secondary)
                        Icon(look.getValue(id).first, null, Modifier.size(20.dp), C.secondary)
                        Text(t("wird.$id"), Modifier.weight(1f), color = C.text, textDecoration = if (on(id)) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                        if (s.lang != "ar") Text(look.getValue(id).second, color = C.secondary)
                    }
                }
            }
        }
    }
}
