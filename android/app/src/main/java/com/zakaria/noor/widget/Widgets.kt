package com.zakaria.noor.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import androidx.glance.*
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.layout.*
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.*
import androidx.glance.unit.ColorProvider
import com.zakaria.noor.MainActivity
import com.zakaria.noor.NoorApp
import com.zakaria.noor.R
import com.zakaria.noor.core.Fasting
import com.zakaria.noor.core.Hijri
import com.zakaria.noor.core.Prayer
import com.zakaria.noor.core.PrayerService
import com.zakaria.noor.data.Preset
import com.zakaria.noor.data.rolled
import com.zakaria.noor.data.tapped
import com.zakaria.noor.notify.Ticker
import com.zakaria.noor.ui.clockText
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

object Widgets {
    val receivers = listOf(PrayerWidgetReceiver::class, RamadanWidgetReceiver::class, TasbihWidgetReceiver::class, VerseWidgetReceiver::class)
    suspend fun updateAll(c: Context) { PrayerWidget().updateAll(c); RamadanWidget().updateAll(c); TasbihWidget().updateAll(c); VerseWidget().updateAll(c) }
    /** Asks the launcher to add a widget; it shows its own confirmation. */
    fun pin(c: Context, receiver: Class<*>): Boolean = AppWidgetManager.getInstance(c).run { isRequestPinAppWidgetSupported && requestPinAppWidget(ComponentName(c, receiver), null, null) }
}

private val white = Color.White
private val soft = Color.White.copy(alpha = 0.75f)
private val gold = Color(0xFFE9C97A)

@Composable private fun T(s: String, size: TextUnit, color: Color = white, bold: Boolean = false, modifier: GlanceModifier = GlanceModifier, lines: Int = 1, align: TextAlign? = null, italic: Boolean = false) =
    Text(s, modifier, TextStyle(ColorProvider(color), size, if (bold) FontWeight.Bold else FontWeight.Normal, if (italic) FontStyle.Italic else null, align), lines)

/** Two texts at the ends of a line, the first one on the side where [app]'s language starts. */
@Composable private fun Ends(app: NoorApp, modifier: GlanceModifier = GlanceModifier, start: @Composable () -> Unit, end: @Composable () -> Unit) {
    val flip = (app.state.lang == "ar") != (app.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { if (flip) end() else start(); Spacer(GlanceModifier.defaultWeight()); if (flip) start() else end() }
}
@Composable private fun side(app: NoorApp): Alignment.Horizontal {
    val flip = (app.state.lang == "ar") != (app.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL)
    return if (flip) Alignment.End else Alignment.Start
}

@Composable private fun Frame(center: Boolean = false, action: androidx.glance.action.Action = actionStartActivity<MainActivity>(), body: @Composable () -> Unit) =
    Box(GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_background)).appWidgetBackground().cornerRadius(24.dp).padding(14.dp).clickable(action),
        if (center) Alignment.Center else Alignment.TopStart) { body() }

/** A countdown that Android itself keeps ticking, so the app does not have to wake up. */
@Composable private fun Countdown(to: Instant) = AndroidRemoteViews(RemoteViews(LocalContext.current.packageName, R.layout.widget_countdown).apply {
    setChronometer(R.id.countdown, SystemClock.elapsedRealtime() + Duration.between(Instant.now(), to).toMillis(), null, true)
    setChronometerCountDown(R.id.countdown, true)
}, GlanceModifier.wrapContentSize())

/** Arabic drawn in the Amiri typeface: widgets cannot load a font themselves. */
private fun calligraphy(c: Context, text: String, sp: Float, width: Dp, color: Color, height: Dp): Bitmap {
    val d = c.resources.displayMetrics.density; val w = (width.value * d).toInt().coerceAtLeast(1)
    val argb = android.graphics.Color.argb((color.alpha * 255).toInt(), (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt())
    var size = sp; var layout: StaticLayout
    do {
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { typeface = ResourcesCompat.getFont(c, R.font.amiri); textSize = size * d; this.color = argb }
        layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, w).setAlignment(Layout.Alignment.ALIGN_CENTER).setTextDirection(TextDirectionHeuristics.RTL).build()
        size *= 0.92f
    } while (layout.height > height.value * d && size > 9)
    return Bitmap.createBitmap(w, layout.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888).also { layout.draw(Canvas(it)) }
}
@Composable private fun Calligraphy(text: String, sp: Float, height: Dp, color: Color = white) {
    val b = calligraphy(LocalContext.current, text, sp, LocalSize.current.width - 28.dp, color, height)
    Image(ImageProvider(b), text, GlanceModifier.fillMaxWidth())
}

@Composable private fun NeedsPlace(app: NoorApp) = Frame(center = true) { T(app.content.t("widget.openNoor", app.state.lang), 14.sp, lines = 4, align = TextAlign.Center) }

// ---- Next prayer: small, medium, large ----

class PrayerWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(120.dp, 110.dp), DpSize(250.dp, 110.dp), DpSize(250.dp, 280.dp)))
    override suspend fun provideGlance(context: Context, id: GlanceId) = (context.applicationContext as NoorApp).let { app -> provideContent { PrayerContent(app) } }
}

@Composable
fun PrayerContent(app: NoorApp) {
    val s = app.state; val c = s.config ?: return NeedsPlace(app); val now = Instant.now(); val lang = s.lang; val h12 = s.settings.hour12
    fun t(k: String) = app.content.t(k, lang)
    val (next, at) = PrayerService.next(c, now) ?: return NeedsPlace(app); val today = now.atZone(c.zone).toLocalDate(); val times = PrayerService.times(c, today) ?: return NeedsPlace(app)
    val isToday = at.atZone(c.zone).toLocalDate() == today; val size = LocalSize.current
    @Composable fun rows(list: List<Prayer>, sp: TextUnit, gap: Dp) = Column(GlanceModifier.fillMaxWidth()) {
        for (p in list) { val on = isToday && p == next; val tint = if (on) gold else if (p.isPrayer) white else soft
            Ends(app, GlanceModifier.padding(vertical = gap), { T(t("prayer.${p.key}"), sp, tint, on) }, { T(clockText(times.getValue(p), h12), sp, tint, on) }) }
    }
    @Composable fun small() = Column(horizontalAlignment = side(app)) {
        T(t("widget.nextPrayer"), 11.sp, soft, true); T(t("prayer.${next.key}"), 22.sp, bold = true); T(clockText(at, h12), 16.sp, gold, true)
        Spacer(GlanceModifier.height(4.dp)); Countdown(at); s.place?.name?.takeIf { it.isNotEmpty() }?.let { T(it, 11.sp, soft) }
    }
    Frame {
        when {
            size.height >= 250.dp -> Column(GlanceModifier.fillMaxWidth()) {
                Ends(app, start = { Column(horizontalAlignment = side(app)) { T(t("widget.nextPrayer"), 11.sp, soft, true); T(t("prayer.${next.key}"), 26.sp, bold = true) } }, end = { if (lang != "ar") T(next.ar, 24.sp, gold, true) })
                Ends(app, start = { T(clockText(at, h12), 18.sp, gold, true) }, end = { Countdown(at) })
                Spacer(GlanceModifier.height(6.dp)); Box(GlanceModifier.fillMaxWidth().height(1.dp).background(ColorProvider(white.copy(alpha = 0.2f)))) {}; Spacer(GlanceModifier.height(4.dp))
                rows(Prayer.entries, 14.sp, 2.dp); Spacer(GlanceModifier.height(6.dp))
                Ends(app, start = { T(Hijri.label(today, s.settings.hijriOffset, lang), 12.sp, soft, true) }, end = { T(s.place?.name.orEmpty(), 12.sp, soft) })
            }
            size.width >= 250.dp -> Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                val flip = side(app) == Alignment.End
                @Composable fun list() = rows(Prayer.five, 13.sp, 1.dp)
                Box(GlanceModifier.defaultWeight()) { if (flip) list() else small() }; Spacer(GlanceModifier.width(14.dp)); Box(GlanceModifier.defaultWeight()) { if (flip) small() else list() }
            }
            else -> small()
        }
    }
}

// ---- Suhoor and iftar, or the days until Ramadan ----

class RamadanWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) = (context.applicationContext as NoorApp).let { app -> provideContent { RamadanContent(app) } }
}

@Composable
fun RamadanContent(app: NoorApp) {
    val s = app.state; val c = s.config ?: return NeedsPlace(app); val now = Instant.now(); val offset = s.settings.hijriOffset
    fun t(k: String, vararg a: Any) = app.content.t(k, s.lang).let { if (a.isEmpty()) it else it.format(*a) }
    val today = now.atZone(c.zone).toLocalDate(); val f = Fasting.next(now, c, offset); val r = Hijri.currentOrNextRamadan(today, offset); val h12 = s.settings.hour12
    Frame {
        Column(GlanceModifier.fillMaxWidth(), horizontalAlignment = side(app)) {
            if (f != null) {
                T(t("widget.ramadanDay", f.day), 11.sp, soft, true)
                Ends(app, start = { T(t(if (f.iftar) "ramadan.iftar" else "ramadan.suhoorEnds"), 18.sp, bold = true) }, end = { T(clockText(f.at, h12), 16.sp, gold, true) })
                Countdown(f.at); T(t(if (f.iftar) "ramadan.suhoorEnds" else "ramadan.iftar") + " " + clockText(f.other, h12), 12.sp, soft)
            } else {
                val wait = ChronoUnit.DAYS.between(today, r.start).toInt(); val shawwal = Hijri.of(today, offset).month == 10
                T(if (shawwal) t("ramadan.shawwal") else t("ramadan.titleYear", r.year), 14.sp, gold, true)
                T(when { r.dayOf(today) != null -> t("ramadan.eidMubarak"); shawwal -> t("ramadan.shawwalShort"); wait == 1 -> t("ramadan.startsTomorrow"); else -> t("ramadan.inDays", wait) }, if (shawwal) 14.sp else 22.sp, bold = true, lines = 2)
                if (!shawwal) T(r.start.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.forLanguageTag("${s.lang}-u-nu-latn"))), 12.sp, soft)
            }
        }
    }
}

// ---- Tasbih: every tap counts ----

class TasbihWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) = (context.applicationContext as NoorApp).let { app -> provideContent { TasbihContent(app) } }
}
class CountAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as NoorApp
        app.state.tasbih = app.state.tasbih.tapped(LocalDate.now().toString()); TasbihWidget().updateAll(context)
    }
}

@Composable
fun TasbihContent(app: NoorApp) {
    val z = app.state.tasbih.rolled(LocalDate.now().toString()); val p = Preset.of(z.preset)
    Frame(center = true, action = actionRunCallback<CountAction>()) {
        Column(GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Calligraphy(p.arabic, 20f, 44.dp, gold)
            T("${z.count}", 38.sp, bold = true, modifier = GlanceModifier.semantics { contentDescription = "tasbih ${z.count}" }); T(if (p.target > 0) "/ ${p.target}" else "∞", 12.sp, soft, true)
        }
    }
}

// ---- Verse, changing every half hour ----

class VerseWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) = (context.applicationContext as NoorApp).let { app -> provideContent { VerseContent(app) } }
}

@Composable
fun VerseContent(app: NoorApp, slot: Long = System.currentTimeMillis() / 1_800_000) {
    val all = app.content.verses; val v = all[((slot * 7) % all.size).toInt()]; val show = app.state.settings.verseDisplay; val tall = LocalSize.current.height
    Frame(center = true) {
        Column(GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (show != "english") Calligraphy(v.arabic, 30f, if (show == "arabic") tall - 60.dp else (tall - 28.dp) * 0.5f)
            Spacer(GlanceModifier.height(4.dp)); Box(GlanceModifier.width(52.dp).height(1.dp).background(ColorProvider(gold))) {}; Spacer(GlanceModifier.height(4.dp))
            if (show != "arabic") T("“${v.english}”", 13.sp, lines = if (show == "english") 4 else 2, align = TextAlign.Center, italic = true)
            Spacer(GlanceModifier.height(4.dp)); T("${v.name} ${v.surah}:${v.ayah}", 11.sp, gold, true)
        }
    }
}

/** Adding the first widget also starts the refresh at each prayer. */
abstract class NoorReceiver : GlanceAppWidgetReceiver() { override fun onEnabled(context: Context) { super.onEnabled(context); Ticker.refresh(context) } }
class PrayerWidgetReceiver : NoorReceiver() { override val glanceAppWidget = PrayerWidget() }
class RamadanWidgetReceiver : NoorReceiver() { override val glanceAppWidget = RamadanWidget() }
class TasbihWidgetReceiver : NoorReceiver() { override val glanceAppWidget = TasbihWidget() }
class VerseWidgetReceiver : NoorReceiver() { override val glanceAppWidget = VerseWidget() }
