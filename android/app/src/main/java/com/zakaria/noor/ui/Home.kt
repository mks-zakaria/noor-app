package com.zakaria.noor.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings as Android
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.WbCloudy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zakaria.noor.Locator
import com.zakaria.noor.notify.Alarms
import com.zakaria.noor.core.DayTimes
import com.zakaria.noor.core.Hijri
import com.zakaria.noor.core.Prayer
import com.zakaria.noor.core.PrayerConfig
import com.zakaria.noor.core.PrayerService
import com.zakaria.noor.data.with
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

val Prayer.icon: ImageVector
    get() = when (this) {
        Prayer.Fajr -> Icons.Default.WbTwilight; Prayer.Sunrise -> Icons.Outlined.LightMode; Prayer.Dhuhr -> Icons.Default.LightMode
        Prayer.Asr -> Icons.Outlined.WbCloudy; Prayer.Maghrib -> Icons.Default.WbTwilight; Prayer.Isha -> Icons.Default.NightsStay
    }

/** Now, ticking once a second while on screen. */
@Composable fun now(): Instant {
    var n by remember { mutableStateOf(Instant.now()) }; val onScreen = LocalOnScreen.current
    LaunchedEffect(onScreen) { n = Instant.now(); while (onScreen) { delay(1000 - System.currentTimeMillis() % 1000); n = Instant.now() } }
    return n
}

/** Now, moving on at each minute and when the app comes back: enough for everything except a countdown. */
@Composable fun minute(): Instant {
    var n by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000 - System.currentTimeMillis() % 60_000); n = Instant.now() } }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { n = Instant.now(); onPauseOrDispose {} }
    return n
}
/** The time left until [at]. Alone in its own function, so each second redraws this text and nothing else. */
@Composable fun Countdown(at: Instant, prefix: String = "", color: androidx.compose.ui.graphics.Color = C.accent, size: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified, weight: FontWeight = FontWeight.SemiBold) =
    Text(prefix + countdown(Duration.between(now(), at), state.lang), color = color, fontSize = size, fontWeight = weight, style = TextStyle(fontFeatureSettings = "tnum"))

@Composable fun clock(at: Instant): String = clockText(at, state.settings.hour12)
fun clockText(at: Instant, hour12: Boolean): String = at.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(if (hour12) "h:mm a" else "HH:mm", Locale.ENGLISH))

fun countdown(d: Duration, lang: String): String {
    val s = maxOf(0, d.seconds); val h = s / 3600; val m = s / 60 % 60
    val (hu, mu, su) = when (lang) { "ar" -> Triple("س", "د", "ث"); "fr" -> Triple("h", "min", "s"); else -> Triple("h", "m", "s") }
    return if (h > 0) "%d%s %02d%s".format(Locale.ENGLISH, h, hu, m, mu) else "%d%s %02d%s".format(Locale.ENGLISH, m, mu, s % 60, su)
}

@Composable
fun HomeScreen() {
    val nav = LocalNav.current; val s = state; val lang = s.lang; val context = androidx.compose.ui.platform.LocalContext.current
    val now = minute()
    val today = now.atZone(ZoneId.systemDefault()).toLocalDate()
    val config = s.config
    val times = remember(config, today) { config?.let { PrayerService.times(it, today) } }
    Page(t("app.name"), back = false, actions = {
        RoundButton(Icons.Default.Settings, t("settings.title")) { nav.open(Screen.Settings) }
    }) {
        item {
            Panel {
                Text(Hijri.label(today, s.settings.hijriOffset, lang), color = C.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                val town = s.place?.name.orEmpty()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Small(today.format(DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.forLanguageTag("$lang-u-nu-latn"))))
                    if (town.isNotEmpty()) { Small("·"); Icon(Icons.Default.NearMe, null, Modifier.size(13.dp), C.secondary); Small(town) }
                }
            }
        }
        if (config != null && times != null) {
            item { NextPrayer(config, now) }
            // Without this permission the adhan can come late, or not until the phone wakes up. Read again at every change of [now].
            if (s.settings.notifications && now.toEpochMilli() > 0 && !Alarms.exactAllowed(context)) item {
                Panel(onClick = { openExactAlarms(context) }) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Default.NotificationsActive, null, tint = C.accent); Text(exactAlarmText(lang), Modifier.weight(1f), color = C.text); Chevron()
                } }
            }
            item { RamadanCard(now, onHome = true) }
            item { PrayerList(times, PrayerService.next(config, now)?.first, today) }
        } else { item { LocationCard() }; item { RamadanCard(now, onHome = true) } }
        if (s.khatmah.today(today) != null) item { KhatmahToday(today) }
        s.reading.lastRead?.let { last ->
            item {
                val surah = content.surahs[last.surah - 1]
                Panel(onClick = { nav.open(Screen.SurahPage(last.surah, last.ayah)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = C.primary)
                        Column(Modifier.weight(1f)) { Small(t("home.continueReading")); Title("${surah.title(lang)} · ${last.surah}:${last.ayah}") }
                        Chevron()
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile(Icons.Default.School, t("home.learn"), C.accent) { nav.open(Screen.Guides) }
                Tile(Icons.Default.Favorite, t("home.favourites"), C.danger) { nav.open(Screen.Favourites) }
                Tile(Icons.Default.TrackChanges, t("tasbih.title"), C.primary) { nav.open(Screen.Tasbih) }
            }
        }
        if (s.usage.showsRate(today)) item { RateCard() }
    }
}

@Composable
fun RowScope.Tile(icon: ImageVector, label: String, tint: androidx.compose.ui.graphics.Color, onClick: () -> Unit) =
    Panel(Modifier.weight(1f).height(88.dp), 14.dp, onClick) {
        Icon(icon, null, tint = tint); Spacer(Modifier.height(8.dp))
        Text(label, color = C.text, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
    }

@Composable
private fun NextPrayer(config: PrayerConfig, now: Instant) {
    val (p, at) = PrayerService.next(config, now) ?: return
    val lang = state.lang
    Panel {
        Small(t("home.nextPrayer"))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(t("prayer.${p.key}"), color = C.primary, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            if (lang != "ar") Text(p.ar, color = C.primary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Title(clock(at))
            Countdown(at, "${t("home.in")} ")
        }
    }
}

@Composable
private fun PrayerList(times: DayTimes, next: Prayer?, today: LocalDate) = Panel(padding = 8.dp) {
    Prayer.entries.forEachIndexed { i, p ->
        val on = p == next
        if (i > 0) HorizontalDivider(color = C.border)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (on) C.selected else C.card).padding(horizontal = 8.dp).heightIn(min = 48.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Icon(p.icon, null, Modifier.size(22.dp), if (on) C.primary else C.secondary)
            Text(t("prayer.${p.key}"), Modifier.weight(1f), color = C.text, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
            if (state.lang != "ar") Text(p.ar, color = C.secondary)
            Text(clock(times.getValue(p)), Modifier.widthIn(min = 56.dp), color = if (on) C.primary else C.text, textAlign = TextAlign.End, style = TextStyle(fontFeatureSettings = "tnum"))
            if (p.isPrayer) PrayerCheck(p, today) else Spacer(Modifier.size(44.dp))
        }
    }
}

/** Tap: prayed on time, or clear. Long press: late, missed, clear. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PrayerCheck(p: Prayer, day: LocalDate) {
    val s = state; val haptic = LocalHapticFeedback.current
    val status = s.worship.log[day.toString()]?.get(p.key)
    var menu by remember { mutableStateOf(false) }
    val label = "${t("prayer.${p.key}")}: ${t("tracker.${status ?: "notLogged"}")}"
    fun set(v: String?) { s.worship = s.worship.with(day.toString(), p.key, v); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).combinedClickable(onLongClick = { menu = true }) { set(if (status == null) "onTime" else null) }
        .semantics { contentDescription = label }, Alignment.Center) {
        when (status) {
            "onTime" -> Icon(Icons.Default.CheckCircle, null, tint = C.primary)
            "late" -> Icon(Icons.Default.Schedule, null, tint = C.accent)
            "missed" -> Icon(Icons.Default.Cancel, null, tint = C.danger)
            else -> Icon(Icons.Outlined.Circle, null, tint = C.secondary)
        }
        DropdownMenu(menu, { menu = false }) {
            for (v in listOf("onTime", "late", "missed", null))
                DropdownMenuItem({ Text(t("tracker.${v ?: "clear"}")) }, { set(v); menu = false })
        }
    }
}

/** Explains why Noor needs the location before Android asks; after a refusal it leads to the settings. */
@Composable
fun LocationCard() {
    val app = LocalApp.current; val context = LocalContext.current; val scope = rememberCoroutineScope()
    var refused by remember { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(Locator.allowed(context)) }
    var searching by remember { mutableStateOf(false) }
    fun find() = scope.launch { searching = true; Locator.update(app); searching = false }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        allowed = it.values.any { ok -> ok }; refused = !allowed
        if (allowed) find()
    }
    Panel {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
            Icon(if (refused) Icons.Default.LocationOff else Icons.Default.LocationOn, null, Modifier.size(36.dp), C.primary)
            if (refused) {
                Small(t("home.locationDenied"), align = TextAlign.Center)
                Button({ context.startActivity(Intent(Android.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }) { Text(t("common.openSettings")) }
            } else {
                Text(t("location.why.title"), color = C.text, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Small(t("location.why.prayer")); Small(t("location.why.qibla")); Small(t("location.why.privacy"), align = TextAlign.Center)
                if (searching) CircularProgressIndicator()
                else Button({ if (allowed) find() else ask.launch(Locator.permissions) }) { Text(t(if (allowed) "common.retry" else "common.continue")) }
            }
        }
    }
}
