package com.zakaria.noor.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.zakaria.noor.data.AdkarCategory
import com.zakaria.noor.data.Dhikr
import com.zakaria.noor.data.Guide
import com.zakaria.noor.data.HisnSection

sealed interface Screen {
    data object Settings : Screen
    data object Guides : Screen
    data class GuidePage(val guide: Guide) : Screen
    data object Favourites : Screen
    data object Tasbih : Screen
    data object Qada : Screen
    data object Khatmah : Screen
    data object Ramadan : Screen
    data object Wird : Screen
    data object QiblaMap : Screen
    data class SurahPage(val number: Int, val ayah: Int = 1) : Screen
    data class Hisn(val section: HisnSection) : Screen
    data class Reader(val title: String, val arabic: String, val subtitle: String, val items: List<Dhikr>) : Screen
}

class Nav {
    var tab by mutableIntStateOf(0)
    val stack = mutableStateListOf<Screen>()
    fun open(s: Screen) { stack.add(s) }
    fun back() { stack.removeLastOrNull() }
}
val LocalNav = staticCompositionLocalOf<Nav> { error("no nav") }

@Composable
fun Root() {
    val nav = remember { Nav() }
    BackHandler(nav.stack.isNotEmpty() || nav.tab != 0) { if (nav.stack.isEmpty()) nav.tab = 0 else nav.back() }
    CompositionLocalProvider(LocalNav provides nav) {
        val s = state; var sharing by remember { mutableStateOf<ShareContent?>(null) }; var celebrate by remember { mutableStateOf<Int?>(null) }
        LifecycleResumeEffect(Unit) { celebrate = s.opened() ?: celebrate; onPauseOrDispose {} }
        val top = nav.stack.lastOrNull()
        CompositionLocalProvider(LocalShare provides { sharing = it }) {
        val saved = rememberSaveableStateHolder()                         // scroll positions of the pages underneath
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        AnimatedContent(nav.stack.size to top, transitionSpec = {
            val way = (if (targetState.first >= initialState.first) 1 else -1) * (if (rtl) -1 else 1)
            (slideInHorizontally(tween(220)) { it / 5 * way } + fadeIn(tween(180))) togetherWith (slideOutHorizontally(tween(220)) { -it / 8 * way } + fadeOut(tween(120)))
        }, label = "page") { (depth, screen) ->
            val key = "$depth ${screen?.let { it::class.simpleName }}"
            // Pages already left start afresh next time; the ones still underneath keep their place.
            DisposableEffect(key) { onDispose { if (depth > nav.stack.size) saved.removeState(key) } }
            saved.SaveableStateProvider(key) {
                when (screen) {
                    null -> Tabs(nav)
                    Screen.Settings -> SettingsScreen()
                    Screen.Guides -> GuidesScreen()
                    is Screen.GuidePage -> GuideScreen(screen.guide)
                    Screen.Favourites -> FavouritesScreen()
                    Screen.Tasbih -> TasbihScreen()
                    Screen.Qada -> QadaScreen()
                    Screen.Khatmah -> KhatmahScreen()
                    Screen.Ramadan -> RamadanScreen()
                    Screen.Wird -> WirdScreen()
                    is Screen.SurahPage -> SurahScreen(screen.number, screen.ayah)
                    is Screen.Hisn -> HisnScreen(screen.section)
                    is Screen.Reader -> ReaderScreen(screen)
                    Screen.QiblaMap -> QiblaMapScreen()
                }
            }
        }
        }
        sharing?.let { ShareSheet(it) { sharing = null } }
        celebrate?.let { Celebration(it) { celebrate = null } }
    }
}

@Composable
private fun Tabs(nav: Nav) {
    val tabs: List<Pair<String, ImageVector>> = listOf(
        "tab.prayer" to Icons.Default.WbTwilight, "tab.qibla" to Icons.Default.Navigation, "tab.quran" to Icons.AutoMirrored.Filled.MenuBook,
        "tab.adkar" to Icons.Default.Favorite, "tab.ibadah" to Icons.Default.Checklist,
    )
    Box(Modifier.fillMaxSize().background(C.background)) {
        val saved = rememberSaveableStateHolder()                         // each tab keeps its place
        key(nav.tab) { saved.SaveableStateProvider(nav.tab) { when (nav.tab) { 0 -> HomeScreen(); 1 -> QiblaScreen(); 2 -> QuranScreen(); 3 -> AdkarScreen(); else -> IbadahScreen() } } }
        Surface(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 18.dp, vertical = 8.dp).widthIn(max = 480.dp),
            shape = CircleShape, color = C.card, shadowElevation = 12.dp, border = BorderStroke(1.dp, C.border)) {
            Row(Modifier.padding(4.dp)) {
                tabs.forEachIndexed { i, (key, icon) ->
                    val on = nav.tab == i; val tint = if (on) C.primary else C.text
                    Column(Modifier.weight(1f).clip(CircleShape).background(if (on) C.selected else C.card)
                        .selectable(on, role = Role.Tab) { nav.tab = i }.padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(icon, null, Modifier.size(24.dp), tint)
                        Text(t(key), color = tint, maxLines = 1, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable fun RoundButton(icon: ImageVector, label: String, tint: Color = C.primary, onClick: () -> Unit) =
    Surface(onClick, Modifier.size(42.dp), shape = CircleShape, color = C.card, shadowElevation = 3.dp) { Box(contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(22.dp), tint) } }

/** A scrolling page. Tabs carry a large title that scrolls away; pushed pages a small one with a back button. */
@Composable
fun Page(title: String, back: Boolean = true, list: LazyListState = rememberLazyListState(), spacing: Dp = 16.dp, actions: @Composable RowScope.() -> Unit = {}, body: LazyListScope.() -> Unit) {
    val nav = LocalNav.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(); val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bar = if (back) 58.dp else 0.dp
    Box(Modifier.fillMaxSize().background(C.background).imePadding(), Alignment.TopCenter) {
        LazyColumn(Modifier.fillMaxHeight().widthIn(max = 700.dp).padding(top = top + bar), list,
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, bottom + if (back) 24.dp else 104.dp), verticalArrangement = Arrangement.spacedBy(spacing)) {
            if (!back) item {
                Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f).padding(horizontal = 4.dp), color = C.text, fontSize = 34.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold); actions()
                }
            }
            body()
        }
        if (back) Row(Modifier.fillMaxWidth().statusBarsPadding().height(58.dp).padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            RoundButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Back", C.text, nav::back)
            Text(title, Modifier.weight(1f), color = C.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Row(Modifier.widthIn(min = 42.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically, actions)
        }
    }
}

@Composable fun openCategory(c: AdkarCategory): () -> Unit {
    val nav = LocalNav.current; val lang = state.lang
    return { nav.open(Screen.Reader(c.title[lang] ?: "", c.title["ar"] ?: "", c.subtitle[lang] ?: "", c.items)) }
}
