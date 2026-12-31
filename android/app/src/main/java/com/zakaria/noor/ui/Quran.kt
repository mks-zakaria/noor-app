package com.zakaria.noor.ui

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zakaria.noor.data.AyahHit
import com.zakaria.noor.data.Bookmark
import com.zakaria.noor.data.Content
import com.zakaria.noor.data.Surah
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

@Composable
fun NumberBadge(n: Int, tint: Color = C.primary, soft: Color = C.primarySoft) =
    Box(Modifier.size(40.dp).background(soft, RoundedCornerShape(10.dp)), Alignment.Center) { Text("$n", color = tint, fontWeight = FontWeight.Bold, fontSize = 14.sp) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuranScreen() {
    val nav = LocalNav.current; val c = content; val s = state; val lang = s.lang
    var query by rememberSaveable { mutableStateOf("") }
    var juz by rememberSaveable { mutableStateOf(false) }
    var hits by remember { mutableStateOf<List<AyahHit>>(emptyList()) }
    LaunchedEffect(query, lang) {
        hits = emptyList()
        if (query.trim().length < 3) return@LaunchedEffect
        delay(250)
        hits = withContext(Dispatchers.Default) { c.search(query, lang) }
    }
    val q = remember(query) { Content.fold(query.trim()) }
    val surahs = remember(q, lang) { c.surahs.filter { q.isEmpty() || q in Content.fold(it.name) || q in Content.fold(it.meaning(lang)) || query.trim() in it.ar || it.n.toString() == q } }
    val marks = s.reading.bookmarks
    Page(t("quran.title"), back = false, spacing = 0.dp) {
        item {
            TextField(query, { query = it }, Modifier.fillMaxWidth().padding(bottom = 14.dp), placeholder = { Text(t("quran.search")) }, singleLine = true, shape = CircleShape,
                colors = TextFieldDefaults.colors(focusedContainerColor = C.border, unfocusedContainerColor = C.border, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Default.Close, t("common.cancel")) } })
        }
        if (query.isEmpty()) item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(!juz, { juz = false }, SegmentedButtonDefaults.itemShape(0, 2), icon = {}) { Text(t("quran.surahs")) }
                SegmentedButton(juz, { juz = true }, SegmentedButtonDefaults.itemShape(1, 2), icon = {}) { Text(t("quran.juzList")) }
            }
        }
        if (query.isEmpty() && juz) {
            item { GroupTitle(t("quran.juzList")) }
            items((1..30).toList()) { j ->
                val m = c.juzStart[j - 1]
                GroupRow(j == 1, j == 30, { nav.open(Screen.SurahPage(m.surah, m.ayah)) }) {
                    NumberBadge(j, C.accent, C.accentSoft)
                    Column(Modifier.weight(1f)) { Title("${t("quran.juz")} $j"); Small("${c.surahs[m.surah - 1].title(lang)} ${m.surah}:${m.ayah} · ${t("quran.page")} ${m.page}") }
                    Chevron()
                }
            }
            return@Page
        }
        if (query.isEmpty() && marks.isNotEmpty()) {
            item { GroupTitle(t("quran.bookmarks")) }
            items(marks.withIndex().toList()) { (i, b) -> BookmarkRow(b, i == 0, i == marks.lastIndex) }
        }
        if (surahs.isNotEmpty()) item { GroupTitle(t(if (query.isEmpty()) "quran.surahs" else "quran.results")) }
        items(surahs.withIndex().toList(), key = { it.value.n }) { (i, x) ->
            GroupRow(i == 0, i == surahs.lastIndex, { nav.open(Screen.SurahPage(x.n)) }) {
                NumberBadge(x.n)
                Column(Modifier.weight(1f)) {
                    Title(x.title(lang))
                    Small((if (lang == "ar") "" else "${x.meaning(lang)} · ") + "${x.ayahs} ${t("quran.ayahs")} · ${t(if (x.meccan) "place.meccan" else "place.medinan")}")
                }
                if (lang != "ar") Text(x.ar, color = C.primary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Chevron()
            }
        }
        if (hits.isNotEmpty()) {
            item { GroupTitle(t("quran.ayahResults", hits.size)) }
            items(hits.withIndex().toList()) { (i, h) ->
                GroupRow(i == 0, i == hits.lastIndex, { nav.open(Screen.SurahPage(h.surah, h.ayah)) }) {
                    Column(Modifier.weight(1f)) {
                        Small("${c.surahs[h.surah - 1].title(lang)} · ${h.surah}:${h.ayah}", color = C.primary)
                        if (Content.hasArabic(h.text)) Arabic(h.text, Modifier.fillMaxWidth(), 18f) else Text(h.text, color = C.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
fun BookmarkRow(b: Bookmark, first: Boolean, last: Boolean) {
    val c = content; val s = state; val nav = LocalNav.current; val lang = s.lang
    val preview by produceState("", b, lang) { value = withContext(Dispatchers.Default) { c.quran(lang)[b.surah - 1][b.ayah - 1] } }
    GroupRow(first, last, { nav.open(Screen.SurahPage(b.surah, b.ayah)) }) {
        Icon(Icons.Default.Bookmark, null, tint = C.accent)
        Column(Modifier.weight(1f)) { Title("${c.surahs[b.surah - 1].title(lang)} · ${b.surah}:${b.ayah}"); Text(preview, color = C.secondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        IconButton({ s.reading = s.reading.copy(bookmarks = s.reading.bookmarks - b) }) { Icon(Icons.Default.Close, t("tracker.clear"), Modifier.size(18.dp), C.secondary) }
    }
}

@Composable
fun SurahScreen(number: Int, start: Int) {
    val c = content; val s = state; val lang = s.lang; val surah = c.surahs[number - 1]
    val texts by produceState<Pair<List<String>, List<String>?>?>(null, number, lang) {
        value = withContext(Dispatchers.Default) { c.quran("ar")[number - 1] to if (lang == "ar") null else c.quran(lang)[number - 1] }
    }
    val list = rememberLazyListState()
    LaunchedEffect(texts != null) {
        if (texts == null) return@LaunchedEffect
        if (start > 1) list.scrollToItem(start)                       // item 0 is the header
        fun keep(ayah: Int) { val b = Bookmark(number, ayah); if (s.reading.lastRead != b) s.reading = s.reading.copy(lastRead = b) }
        // Saved once the page rests or is left, not at every ayah that passes by.
        try { snapshotFlow { maxOf(1, list.firstVisibleItemIndex) }.distinctUntilChanged().collectLatest { delay(400); keep(it) } }
        finally { keep(maxOf(1, list.firstVisibleItemIndex)) }
    }
    LaunchedEffect(texts != null) {
        if (texts == null) return@LaunchedEffect
        val pages = withContext(Dispatchers.Default) { c.meta }
        delay(600)                                                    // after the jump to the first ayah
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.distinctUntilChanged().collect { last ->
            val i = if (last < 1) -1 else c.index(number, minOf(last, surah.ayahs))
            // A page counts once its last ayah has been on screen.
            if (i >= 0) s.khatmah.reached(if (i == pages.lastIndex || pages[i + 1].page != pages[i].page) pages[i].page else pages[i].page - 1, java.time.LocalDate.now()).let { if (it != s.khatmah) s.khatmah = it }
        }
    }
    // Hands-free reading: the page glides; a finger on it pauses the glide.
    var gliding by remember { mutableStateOf(false) }
    val speeds = listOf(12, 20, 30, 45, 65); val speed = s.settings.scrollSpeed.coerceIn(speeds.indices); val px = with(LocalDensity.current) { 1.dp.toPx() }
    val view = LocalView.current
    LaunchedEffect(gliding, speed) {
        var last = withFrameNanos { it }
        while (gliding) withFrameNanos { now ->
            if (!list.isScrollInProgress) { list.dispatchRawDelta(speeds[speed] * px * (now - last) / 1e9f); if (!list.canScrollForward) gliding = false }
            last = now
        }
    }
    DisposableEffect(gliding) { view.keepScreenOn = gliding; onDispose { view.keepScreenOn = false } }
    val setScale = { v: Float -> s.settings = s.settings.copy(quranScale = v.coerceIn(0.8f, 1.8f)) }; val scale = s.settings.quranScale

    val marks by remember { derivedStateOf { s.reading.bookmarks } }    // the ayahs redraw for a bookmark, not for the reading position

    Box(Modifier.fillMaxSize()) {
        Page(surah.title(lang), list = list, actions = {
            RoundButton(Icons.Default.ArrowCircleDown, t("quran.autoScroll"), if (gliding) C.primary else C.accent) { gliding = !gliding }
            Box {
                var menu by remember { mutableStateOf(false) }
                RoundButton(Icons.Default.FormatSize, t("quran.largerArabic")) { menu = true }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(t("quran.largerArabic")) }, { setScale(scale + 0.1f) }, leadingIcon = { Icon(Icons.Default.TextIncrease, null) })
                    DropdownMenuItem({ Text(t("quran.smallerArabic")) }, { setScale(scale - 0.1f) }, leadingIcon = { Icon(Icons.Default.TextDecrease, null) })
                    DropdownMenuItem({ Text(t("quran.resetSize")) }, { setScale(1f); menu = false }, leadingIcon = { Icon(Icons.Default.Refresh, null) })
                }
            }
            Recitation(number)
        }) {
            item {
                Panel {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Arabic(surah.ar, size = 30f * scale, color = C.primary, weight = FontWeight.Bold)
                        Small(if (lang == "ar") "${surah.ayahs} ${t("quran.ayahs")}" else "${surah.name} · ${surah.meaning(lang)}")
                        if (number != 1 && number != 9) Arabic(Content.BISMILLAH, Modifier.padding(top = 8.dp), 22f * scale, weight = FontWeight.SemiBold, align = TextAlign.Center)
                    }
                }
            }
            val pair = texts
            if (pair == null) item { Box(Modifier.fillMaxWidth(), Alignment.Center) { CircularProgressIndicator() } }
            else itemsIndexed(pair.first, key = { i, _ -> i }) { i, ar ->
                val mark = Bookmark(number, i + 1); val on = mark in marks; val meaning = pair.second?.getOrNull(i) ?: ""
                Panel {
                    Arabic(ar, Modifier.fillMaxWidth(), 24f * scale, weight = FontWeight.Medium)
                    if (meaning.isNotEmpty()) Text(meaning, Modifier.padding(top = 8.dp), color = C.secondary, fontSize = 16.sp, lineHeight = 22.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${t("quran.page")} ${c.page(number, i + 1)}", color = C.secondary, fontSize = 11.sp)
                        Text("$number:${i + 1}", Modifier.background(C.primarySoft, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp), color = C.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        ShareButton(ShareContent(ar, "", meaning, "${surah.title(lang)} · $number:${i + 1}"))
                        IconButton({ s.reading = s.reading.copy(bookmarks = if (on) s.reading.bookmarks - mark else listOf(mark) + s.reading.bookmarks) }) {
                            Icon(if (on) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder, "${t("quran.bookmarks")} ${i + 1}", tint = C.accent)
                        }
                    }
                }
            }
        }
        if (gliding) Surface(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp), shape = CircleShape, color = C.card, shadowElevation = 10.dp, border = androidx.compose.foundation.BorderStroke(1.dp, C.border)) {
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                val set = { v: Int -> s.settings = s.settings.copy(scrollSpeed = v) }
                IconButton({ set(speed - 1) }, enabled = speed > 0) { Icon(Icons.Default.Remove, t("quran.slower")) }
                Column(Modifier.widthIn(min = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text(t("quran.autoScroll"), color = C.secondary, fontSize = 11.sp); Text("${speed + 1}/5", color = C.text, fontWeight = FontWeight.Bold) }
                IconButton({ set(speed + 1) }, enabled = speed < 4) { Icon(Icons.Default.Add, t("quran.faster")) }
                IconButton({ gliding = false }) { Icon(Icons.Default.Stop, t("quran.stopScroll"), tint = C.danger) }
            }
        }
    }
}

/** Streams the surah recited by Mishary Rashid Alafasy; stops when the page closes. */
@Composable
private fun Recitation(number: Int) {
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var loading by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    val context = LocalContext.current; val offline = t("net.offline")
    fun say() = android.widget.Toast.makeText(context, offline, android.widget.Toast.LENGTH_LONG).show()
    fun stop() { player?.release(); player = null; loading = false; playing = false }
    DisposableEffect(number) { onDispose { stop() } }
    if (loading) CircularProgressIndicator(Modifier.padding(9.dp).size(24.dp), strokeWidth = 2.dp)
    else RoundButton(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) "Pause" else "Play") {
        val p = player
        if (p != null) { if (playing) p.pause() else p.start(); playing = !playing }
        else if (context.getSystemService(android.net.ConnectivityManager::class.java).activeNetwork == null) say() else {
            loading = true
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                setOnPreparedListener { loading = false; playing = true; it.start() }
                setOnCompletionListener { stop() }
                setOnErrorListener { _, _, _ -> stop(); say(); true }
                runCatching { setDataSource("https://server8.mp3quran.net/afs/%03d.mp3".format(java.util.Locale.ENGLISH, number)); prepareAsync() }.onFailure { stop() }
            }
        }
    }
}
