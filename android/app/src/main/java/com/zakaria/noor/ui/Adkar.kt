package com.zakaria.noor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zakaria.noor.data.Dhikr
import com.zakaria.noor.data.HisnSection
import com.zakaria.noor.data.get3

@Composable
fun LinkRow(icon: ImageVector, title: String, subtitle: String, count: Int?, onClick: () -> Unit) = Panel(padding = 14.dp, onClick = onClick) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Bubble(icon)
        Column(Modifier.weight(1f)) { Title(title); if (subtitle.isNotEmpty()) Text(subtitle, color = C.secondary, fontSize = 13.sp, maxLines = if (count != null) 1 else 3, overflow = TextOverflow.Ellipsis) }
        if (count != null) Text("$count", color = C.accent, fontWeight = FontWeight.Bold)
        Chevron()
    }
}

@Composable
fun AdkarScreen() {
    val nav = LocalNav.current; val c = content; val lang = state.lang
    Page(t("adkar.title"), back = false) {
        fun section(title: String, header: ImageVector, vararg rows: Pair<String, ImageVector>) {
            item(contentType = "title") { SectionTitle(t(title), header) }
            for ((key, icon) in rows) item(contentType = "row") { val it = c.adkar.first { a -> a.key == key }; LinkRow(icon, it.title.get3(lang), it.subtitle.get3(lang), it.items.size, openCategory(it)) }
        }
        section("adkar.daily", Icons.Default.LightMode, "morning" to Icons.Default.WbTwilight, "evening" to Icons.Default.NightsStay)
        section("adkar.quranSunnah", Icons.Default.Book, "quran-dua" to Icons.Default.AutoStories, "sunnah-dua" to Icons.Default.FormatQuote)
        item { SectionTitle(t("adkar.hisn"), Icons.Default.Book); Small(t("adkar.hisnSubtitle"), Modifier.padding(top = 8.dp)) }
        items(c.hisn, contentType = { "row" }) { LinkRow(symbol(it.icon), it.title.get3(lang), it.subtitle.get3(lang), it.chapters.size) { nav.open(Screen.Hisn(it)) } }
        section("adkar.themed", Icons.Default.AutoAwesome, "rizq" to Icons.Default.VolunteerActivism, "hajah" to Icons.Default.VolunteerActivism, "karb" to Icons.Default.VolunteerActivism)
    }
}

@Composable
fun HisnScreen(section: HisnSection) {
    val nav = LocalNav.current; val lang = state.lang
    Page(section.title.get3(lang)) {
        item {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                Box(Modifier.size(60.dp).background(C.primarySoft, RoundedCornerShape(16.dp)), Alignment.Center) { Icon(symbol(section.icon), null, Modifier.size(30.dp), C.primary) }
                Arabic(section.title["ar"] ?: "", size = 24f, weight = FontWeight.Bold, align = TextAlign.Center)
                Small("${section.title.get3(lang)} · ${section.chapters.size} ${t("hisn.chapters")}")
            }
        }
        items(section.chapters) { ch ->
            val label = "${t("hisn.chapter")} ${ch.number}"
            Panel(padding = 14.dp, onClick = { nav.open(Screen.Reader(ch.title.get3(lang), ch.title["ar"] ?: "", label, ch.items)) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(34.dp).background(C.primarySoft, CircleShape), Alignment.Center) { Text("${ch.number}", color = C.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    Column(Modifier.weight(1f)) {
                        Arabic(ch.title["ar"] ?: "", Modifier.fillMaxWidth(), 17f, weight = FontWeight.SemiBold)
                        Small((if (lang == "ar") "" else ch.title.get3(lang) + " · ") + "${ch.items.size} ${t("hisn.duas")}")
                    }
                    Chevron()
                }
            }
        }
    }
}

/** Tap a card to count; a finished dhikr leaves the list and adds one to the total. */
@Composable
fun ReaderScreen(r: Screen.Reader) {
    val s = state; val haptic = LocalHapticFeedback.current
    var left by remember { mutableStateOf(r.items.associate { it.id to it.count }) }
    val open = r.items.filter { left.getValue(it.id) > 0 }
    Page(r.title, actions = { RoundButton(Icons.Default.Refresh, t("adkar.reset")) { left = r.items.associate { it.id to it.count } } }) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Arabic(r.arabic, size = 22f, weight = FontWeight.Bold, align = TextAlign.Center)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Small(r.subtitle, Modifier.weight(1f)); Text("${r.items.size - open.size}/${r.items.size}", color = C.primary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (open.isEmpty()) item {
            Panel {
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                    Icon(Icons.Default.CheckCircle, null, Modifier.size(44.dp), C.primary)
                    Text(t("adkar.allDone"), color = C.text, textAlign = TextAlign.Center)
                    OutlinedButton({ left = r.items.associate { it.id to it.count } }) { Text(t("adkar.reset")) }
                }
            }
        }
        items(open, key = { it.id }) { d ->
            DhikrCard(d, left.getValue(d.id), Modifier.animateItem()) {
                val n = left.getValue(d.id) - 1
                if (n < 0) return@DhikrCard                          // already finished, its card is fading out
                left = left + (d.id to n)
                haptic.performHapticFeedback(if (n == 0) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                if (n == 0) s.reading = s.reading.copy(adkarDone = s.reading.adkarDone + 1)
            }
        }
    }
}

@Composable
fun DhikrCard(d: Dhikr, left: Int?, modifier: Modifier = Modifier, onTap: (() -> Unit)? = null) {
    val s = state; val lang = s.lang; val fav = d.id in s.reading.favourites
    Panel(modifier, onClick = onTap) {
        Arabic(d.arabic, Modifier.fillMaxWidth(), 22f)
        if (lang != "ar" && d.translit.isNotEmpty()) Text(d.translit, Modifier.padding(top = 8.dp), color = C.primary, fontSize = 14.sp)
        if (d.meaning(lang).isNotEmpty()) Text(d.meaning(lang), Modifier.padding(top = 8.dp), color = C.secondary, fontSize = 15.sp, lineHeight = 21.sp)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Small(d.reference, Modifier.weight(1f))
            IconButton({ s.reading = s.reading.copy(favourites = if (fav) s.reading.favourites - d.id else listOf(d.id) + s.reading.favourites) }) {
                Icon(if (fav) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder, t("home.favourites"), Modifier.size(20.dp), if (fav) C.danger else C.secondary)
            }
            ShareButton(ShareContent(d.arabic, d.translit, d.meaning(lang).ifEmpty { d.en }, d.reference))
            if (left != null) Row(Modifier.clip(CircleShape).background(C.accentSoft).padding(horizontal = 14.dp, vertical = 8.dp).semantics { contentDescription = "left ${d.id} $left" },
                Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                Icon(Icons.Default.TouchApp, null, Modifier.size(16.dp), C.accent); Text("$left×", color = C.accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun FavouritesScreen() {
    val s = state; val c = content; val nav = LocalNav.current; val lang = s.lang; val marks = s.reading.bookmarks
    Page(t("favourites.title"), spacing = 0.dp) {
        if (s.reading.favourites.isEmpty() && marks.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(vertical = 90.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.FavoriteBorder, null, Modifier.size(52.dp), C.secondary); Title(t("favourites.empty")); Small(t("favourites.emptyDesc"), align = TextAlign.Center)
            }
        }
        if (marks.isNotEmpty()) item { GroupTitle(t("favourites.quran")) }
        items(marks.withIndex().toList()) { (i, b) -> BookmarkRow(b, i == 0, i == marks.lastIndex) }
        if (s.reading.favourites.isNotEmpty()) item { GroupTitle(t("favourites.adkar")) }
        items(s.reading.favourites.mapNotNull(c::dhikr)) { DhikrCard(it, null, Modifier.padding(bottom = 12.dp)) }
    }
}

@Composable fun GroupTitle(text: String) = Text(text, Modifier.padding(start = 16.dp, top = 18.dp, bottom = 8.dp), C.secondary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)

@Composable
fun GuidesScreen() {
    val nav = LocalNav.current; val c = content; val lang = state.lang
    Page(t("guides.title"), spacing = 0.dp) {
        for (section in listOf("purification", "prayer", "types")) {
            val rows = c.guides.filter { it.section == section }
            item { GroupTitle(t("guides.$section")) }
            items(rows.withIndex().toList()) { (i, g) ->
                GroupRow(i == 0, i == rows.lastIndex, { nav.open(Screen.GuidePage(g)) }) {
                    Box(Modifier.width(40.dp), Alignment.Center) { Icon(symbol(g.icon), null, tint = C.primary) }
                    Column(Modifier.weight(1f)) { Title(g.title.get3(lang)); Text(g.summary.get3(lang), color = C.secondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    Chevron()
                }
            }
        }
    }
}

@Composable
fun GuideScreen(g: com.zakaria.noor.data.Guide) {
    val lang = state.lang
    Page(g.title.get3(lang)) {
        item { Panel { Text(g.summary.get3(lang), color = C.secondary, lineHeight = 22.sp) } }
        items(g.steps.withIndex().toList()) { (i, step) ->
            Panel {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(28.dp).background(C.primarySoft, CircleShape), Alignment.Center) { Text("${i + 1}", color = C.primary, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Title(step.title.get3(lang)); Text(step.body.get3(lang), color = C.secondary, fontSize = 15.sp, lineHeight = 22.sp) }
                }
                if (step.arabic.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 10.dp), color = C.border)
                    Arabic(step.arabic, Modifier.fillMaxWidth(), 20f, C.primary, FontWeight.Medium)
                    if (lang != "ar" && step.translit.isNotEmpty()) Small(step.translit)
                }
            }
        }
    }
}
