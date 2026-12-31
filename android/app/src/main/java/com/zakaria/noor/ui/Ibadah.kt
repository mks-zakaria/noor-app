package com.zakaria.noor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zakaria.noor.core.Prayer
import com.zakaria.noor.data.*
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun IbadahScreen() {
    val s = state; val nav = LocalNav.current; val w = s.worship; val today = LocalDate.now()
    Page(t("tab.ibadah"), back = false) {
        item {
            Panel(padding = 8.dp) {
                Row(Modifier.fillMaxWidth().padding(8.dp), Arrangement.SpaceBetween) {
                    Title(t("tracker.today")); Text("${w.prayed(today)}/5", color = C.primary, fontWeight = FontWeight.SemiBold)
                }
                for (p in Prayer.five) {
                    HorizontalDivider(color = C.border)
                    Row(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        Icon(p.icon, null, Modifier.size(22.dp), C.secondary)
                        Text(t("prayer.${p.key}"), Modifier.weight(1f), color = C.text)
                        w.log[today.toString()]?.get(p.key)?.let { Small(t("tracker.$it")) }
                        PrayerCheck(p, today)
                    }
                }
                Small(t("tracker.hint"), Modifier.padding(8.dp))
            }
        }
        item {
            Panel {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { val n = w.streak(today); val tint = if (n > 0) C.accent else C.secondary
                    Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.LocalFireDepartment, null, Modifier.size(22.dp), tint); Title(" " + t("tracker.streak", n), color = tint) }; Small(t("tracker.last7")) }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
                    for (i in 6 downTo 0) {
                        val day = today.minusDays(i.toLong()); val n = w.prayed(day)
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().height(34.dp).background(if (n == 0) C.background else C.primary.copy(alpha = 0.25f + 0.15f * n), RoundedCornerShape(6.dp)), Alignment.Center) {
                                Text("$n", color = if (n >= 3) C.card else C.secondary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            Small(day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.forLanguageTag(s.lang)), color = if (i == 0) C.primary else C.secondary)
                        }
                    }
                }
            }
        }
        if (s.khatmah.today(today) != null) item { KhatmahToday(today) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Tile(Icons.Default.AutoStories, t("khatmah.title"), C.primary) { nav.open(Screen.Khatmah) }
                Tile(Icons.Default.TrackChanges, t("tasbih.title"), C.accent) { nav.open(Screen.Tasbih) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Tile(Icons.Default.NightsStay, t("ramadan.title"), C.accent) { nav.open(Screen.Ramadan) }
                Tile(Icons.Default.Checklist, t("wird.title"), C.primary) { nav.open(Screen.Wird) }
            }
        }
        item { LinkRow(Icons.Default.Restore, t("qada.title"), t("qada.summary", w.qada.values.sum(), w.fasts), null) { nav.open(Screen.Qada) } }
    }
}

@Composable
fun QadaScreen() {
    val s = state; val w = s.worship
    @Composable fun row(label: String, n: Int, change: (Int) -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = C.text)
        IconButton({ change(-1) }) { Icon(Icons.Default.Remove, "$label −") }
        Text("$n", color = C.primary, fontWeight = FontWeight.SemiBold)
        IconButton({ change(1) }) { Icon(Icons.Default.Add, "$label +") }
    }
    Page(t("qada.title")) {
        item { Panel { Title(t("qada.prayers")); for (p in Prayer.five) row(t("prayer.${p.key}"), w.qada[p.key] ?: 0) { s.worship = w.withQada(p.key, it) }; Small(t("qada.prayersFooter")) } }
        item { Panel { row(t("qada.fasts"), w.fasts) { s.worship = w.copy(fasts = maxOf(0, w.fasts + it)) } } }
    }
}

@Composable
fun TasbihScreen() {
    val s = state; val lang = s.lang; val haptic = LocalHapticFeedback.current
    val z = s.tasbih.rolled(LocalDate.now().toString()); val p = Preset.of(z.preset)
    var choosing by remember { mutableStateOf(false) }
    Page(t("tasbih.title"), actions = { RoundButton(Icons.Default.Refresh, t("tasbih.reset")) { s.tasbih = z.copy(count = 0) } }) {
        item {
            Panel(onClick = { choosing = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Arabic(p.arabic, size = 24f, color = C.primary, weight = FontWeight.SemiBold)
                        if (lang != "ar") Small("${p.translit} · ${p.meaning(lang)}")
                    }
                    Icon(Icons.Default.UnfoldMore, t("tasbih.choose"), tint = C.secondary)
                }
            }
        }
        item {
            val soft = C.primarySoft; val main = C.primary; val done = if (p.target > 0) z.count / p.target.toFloat() else 0f
            Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), Alignment.Center) {
                Box(Modifier.size(280.dp).clip(CircleShape).clickable {
                    val n = s.tasbih.tapped(LocalDate.now().toString())
                    haptic.performHapticFeedback(if (n.rounds > z.rounds) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                    s.tasbih = n
                }.semantics { contentDescription = "tasbih.counter ${z.count}" }, Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val w = 14.dp.toPx(); val at = Offset(w / 2, w / 2); val size = Size(size.width - w, size.height - w)
                        drawArc(soft, 0f, 360f, false, at, size, style = Stroke(w)); drawArc(main, -90f, 360 * done, false, at, size, style = Stroke(w, cap = StrokeCap.Round))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${z.count}", color = C.text, fontSize = 76.sp, fontWeight = FontWeight.Bold)
                        Text(if (p.target > 0) "/ ${p.target}" else t("tasbih.free"), color = C.secondary); Small(t("tasbih.tap"))
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((k, v) in listOf("tasbih.today" to z.today, "tasbih.rounds" to z.rounds, "tasbih.lifetime" to z.lifetime))
                    Panel(Modifier.weight(1f), 10.dp) { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { Title("$v", color = C.primary); Small(t(k)) } }
            }
        }
        item { Small(t("tasbih.controlsHint")) }
    }
    if (choosing) Choices(t("tasbih.choose"), Preset.all.map { it.id to (it.arabic + if (lang == "ar") "" else "\n${it.meaning(lang)}") + if (it.target > 0) "  ${it.target}×" else "  ∞" }, p.id, { choosing = false }) {
        if (it != z.preset) s.tasbih = z.copy(preset = it, count = 0)
    }
}
