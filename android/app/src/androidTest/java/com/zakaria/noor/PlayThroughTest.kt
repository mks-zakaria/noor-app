package com.zakaria.noor

import android.app.Activity
import android.app.Application
import android.app.NotificationManager
import android.graphics.Point
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.compose
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import com.zakaria.noor.core.Prayer
import com.zakaria.noor.core.PrayerService
import com.zakaria.noor.data.*
import com.zakaria.noor.notify.Alarms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * Uses the real app through its screens, from an empty save, then waits for a real adhan alarm.
 * It ERASES the save of the app on the device it runs on.
 */
@RunWith(AndroidJUnit4::class)
class PlayThroughTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as NoorApp
    private val device = UiDevice.getInstance(instrumentation)
    private val s get() = app.state
    @Volatile private var front: Activity? = null
    private var shots = 0

    private fun step(text: String) = Log.i("PlayThrough", text)
    private fun t(key: String) = app.content.t(key, s.lang)
    /** What is really on disk, read again as after a restart. */
    private fun saved() = AppState(app)
    private fun shot(name: String) { SystemClock.sleep(500); device.takeScreenshot(File(app.filesDir, "shot%02d-$name.png".format(++shots))) }

    /** Setting the service info drops Android's cached copy of the screen, which can go stale. */
    private fun refresh() { instrumentation.uiAutomation.apply { serviceInfo = serviceInfo } }

    private fun waitFor(what: String, ms: Long = 10_000, check: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + ms
        while (true) {
            refresh()
            if (runCatching(check).getOrDefault(false)) return
            if (SystemClock.elapsedRealtime() >= end) {
                // Only this app: other apps and notifications on a real phone are private.
                if (front != null && device.currentPackageName == app.packageName) shot("failure")
                val seen = device.findObjects(By.pkg(app.packageName).textContains("")).mapNotNull { runCatching { it.text }.getOrNull() }.filter { it.isNotBlank() }
                throw AssertionError("timed out waiting for: $what. Screen ${front?.javaClass?.simpleName}: $seen")
            }
            SystemClock.sleep(150)
        }
    }

    private fun find(by: BySelector, ms: Long = 10_000): UiObject2 {
        var found: UiObject2? = null
        waitFor("$by", ms) { found = device.findObject(by); found != null }
        return found!!
    }
    private fun text(v: String) = find(By.text(v))
    private fun desc(v: String) = find(By.desc(v))

    // Touches go straight to the app's own window: Xiaomi phones refuse simulated system touches.
    private fun drag(from: Point, to: Point, steps: Int, hold: Long = 0) {
        val activity = front ?: throw AssertionError("the app is not in front")
        val origin = IntArray(2).also { activity.window.decorView.getLocationOnScreen(it) }
        val start = SystemClock.uptimeMillis()
        fun send(action: Int, x: Float, y: Float) {
            val e = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x - origin[0], y - origin[1], 0)
            e.source = InputDevice.SOURCE_TOUCHSCREEN
            instrumentation.runOnMainSync { activity.dispatchTouchEvent(e) }
            e.recycle(); SystemClock.sleep(16)
        }
        send(MotionEvent.ACTION_DOWN, from.x.toFloat(), from.y.toFloat())
        SystemClock.sleep(hold)
        for (i in 1..steps) { val f = i / steps.toFloat(); send(MotionEvent.ACTION_MOVE, from.x + (to.x - from.x) * f, from.y + (to.y - from.y) * f) }
        if (steps > 0) SystemClock.sleep(120)                          // no fling
        send(MotionEvent.ACTION_UP, to.x.toFloat(), to.y.toFloat())
    }
    /** Pages slide in: touch only what stands still. */
    private fun UiObject2.tap(hold: Long = 0) {
        var at = visibleCenter
        for (i in 1..20) { SystemClock.sleep(40); val now = visibleCenter; if (now == at) break; at = now }
        drag(at, at, 0, hold)
    }

    /** Scrolls down until it is fully on screen, clear of the bottom bar. */
    private fun scrollTo(by: BySelector): UiObject2 {
        val w = device.displayWidth; val h = device.displayHeight
        repeat(40) {
            refresh()
            device.findObject(by)?.let { if (it.visibleCenter.y < h * 0.82) return it }
            drag(Point(w / 2, (h * 0.7).toInt()), Point(w / 2, (h * 0.35).toInt()), 15); SystemClock.sleep(200)
        }
        return find(by, 500)
    }
    private fun scrollTop(by: BySelector) {
        val w = device.displayWidth; val h = device.displayHeight
        repeat(8) { refresh(); if (device.hasObject(by)) return; drag(Point(w / 2, (h * 0.35).toInt()), Point(w / 2, (h * 0.7).toInt()), 15); SystemClock.sleep(200) }
        find(by, 500)
    }
    private fun tab(key: String) {
        waitFor("tab $key") { device.hasObject(By.text(t(key))) }
        device.findObjects(By.text(t(key))).maxBy { it.visibleCenter.y }.tap(); SystemClock.sleep(400)
    }
    @Suppress("DEPRECATION") private fun back() { instrumentation.runOnMainSync { front?.onBackPressed() }; SystemClock.sleep(400) }
    private fun launch() { device.executeShellCommand("am start --activity-clear-task -n ${app.packageName}/${MainActivity::class.java.name}") }

    /** Xiaomi phones do not let a test grant permissions: then the person holding the phone must tap Allow. */
    private fun allowNotifications() {
        if (Alarms.canNotify(app)) return
        runCatching { instrumentation.uiAutomation.grantRuntimePermission(app.packageName, android.Manifest.permission.POST_NOTIFICATIONS) }
        if (Alarms.canNotify(app)) return
        step("TAP ALLOW: notifications"); instrumentation.runOnMainSync { front!!.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 9) }
        waitFor("notifications allowed by hand", 90_000) { Alarms.canNotify(app) }
    }
    /** Distinct colours in the upper half of the screen: an empty map has only a few. */
    private fun colours(): Int {
        val b = instrumentation.uiAutomation.takeScreenshot().copy(android.graphics.Bitmap.Config.ARGB_8888, false); val seen = HashSet<Int>()
        for (y in b.height / 5 until b.height / 2 step 6) for (x in 0 until b.width step 6) seen += b.getPixel(x, y)
        return seen.size
    }
    private fun online() = app.getSystemService(android.net.ConnectivityManager::class.java).activeNetwork != null

    private fun watchFront() {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) { front = a }
            override fun onActivityPaused(a: Activity) { if (front === a) front = null }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }

    @Test fun useTheApp() {
        watchFront()
        instrumentation.runOnMainSync {
            s.settings = Settings(language = "en", theme = "light"); s.place = null
            s.worship = Worship(); s.reading = Reading(); s.tasbih = Tasbih()
            s.khatmah = com.zakaria.noor.core.Khatmah(); s.ramadan = RamadanLog(); s.wird = Wird(); s.usage = Usage()
        }
        launch()

        // ---- Prayer tab ----
        if (!Locator.allowed(app)) { text(t("location.why.title")); text(t("common.continue")); shot("location"); step("location is explained before it is asked") }
        val casablanca = Place(33.5731, -7.5898, "Casablanca", "MA")
        instrumentation.runOnMainSync { s.place = casablanca }
        assertEquals("the ministry's method in Morocco", "morocco", s.settings.method)
        text(t("home.nextPrayer"))
        val today = LocalDate.now(); val times = PrayerService.times(s.config!!, today)!!
        val hm = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
        for (p in Prayer.entries) text(times.getValue(p).atZone(java.time.ZoneId.systemDefault()).format(hm))
        shot("home"); step("six times shown")

        desc("Asr: ${t("tracker.notLogged")}").tap()
        waitFor("Asr saved on time") { saved().worship.log[today.toString()]?.get("asr") == "onTime" }
        desc("Isha: ${t("tracker.notLogged")}").tap(hold = 900)
        text(t("tracker.missed")); shot("menu")
        // The menu is a separate window, out of reach of our touches on Xiaomi: use its own click action.
        device.findObject(By.text(t("tracker.missed"))).let { o -> generateSequence(o) { it.parent }.first { it.isClickable } }.let(::clickNode)
        waitFor("Isha missed and owed") { saved().worship.let { it.log[today.toString()]?.get("isha") == "missed" && it.qada["isha"] == 1 } }
        step("tracker and Qada work")

        // ---- Qibla ----
        tab("tab.qibla")
        val bearing = PrayerService.qibla(casablanca.lat, casablanca.lng)
        assertTrue("Qibla from Casablanca is about 94 degrees: $bearing", bearing in 92.0..96.0)
        find(By.textStartsWith("${Math.round(bearing)}°")); shot("qibla"); step("Qibla ${Math.round(bearing)} degrees")

        // ---- Quran ----
        tab("tab.quran")
        text("Al-Fatihah"); shot("quran")
        find(By.clazz("android.widget.EditText")).text = "الرحمن"
        find(By.textStartsWith("Ayahs ("), 20_000); shot("search"); step("search without vowels finds ayahs")
        find(By.clazz("android.widget.EditText")).text = "Mulk"
        text("Al-Mulk").tap()
        waitFor("surah 67 open and remembered", 20_000) { saved().reading.lastRead?.surah == 67 }
        desc("${t("quran.bookmarks")} 1").tap()
        waitFor("bookmark saved") { saved().reading.bookmarks == listOf(Bookmark(67, 1)) }
        shot("surah"); back(); step("surah, bookmark")

        // ---- Adkar ----
        tab("tab.adkar"); shot("adkar")
        val morning = app.content.adkar.first { it.key == "morning" }
        text(morning.title.get3("en")).tap()
        for (d in morning.items) {
            repeat(d.count) { i ->
                val left = d.count - i
                val by = By.desc("left ${d.id} $left"); var o = scrollTo(by)
                // A finished card fades and the next ones slide up: tap only once this one stands still.
                var y = -1; waitFor("$by still") { o = device.findObject(by); val same = o.visibleBounds.centerY() == y; y = o.visibleBounds.centerY(); same }
                drag(Point(o.visibleBounds.centerX(), o.visibleBounds.centerY()), Point(o.visibleBounds.centerX(), o.visibleBounds.centerY()), 0)
            }
            waitFor("${d.id} finished") { !device.hasObject(By.descStartsWith("left ${d.id} ")) }
        }
        text(t("adkar.allDone")); assertEquals(morning.items.size, saved().reading.adkarDone)
        shot("adkar-done"); back(); step("morning adkar counted to the end")
        scrollTo(By.text(app.content.hisn.first().title.get3("en"))).tap()
        text(app.content.hisn.first().chapters.first().number.toString()); shot("hisn"); back()

        // ---- Ibadah and tasbih ----
        tab("tab.ibadah"); text("1/5"); shot("ibadah")
        scrollTo(By.text(t("tasbih.title"))).tap()
        repeat(33) { n -> desc("tasbih.counter $n").tap() }
        waitFor("33 then the next dhikr") { saved().tasbih.let { it.rounds == 1 && it.preset == "alhamdulillah" && it.lifetime == 33 } }
        shot("tasbih"); back(); step("tasbih moves on after 33")

        // ---- Khatmah, Ramadan, wird ----
        scrollTo(By.text(t("khatmah.title"))).tap(); text(t("khatmah.start")).tap()
        val month = t("khatmah.preset.inDays").format(30, 21)
        find(By.text(month)).let { o -> generateSequence(o) { it.parent }.first { it.isClickable } }.let(::clickNode)
        text(t("khatmah.pages").format(1, 21)); text(t("khatmah.markRead")).tap()
        waitFor("21 pages read") { saved().khatmah.plan?.read == 21 }
        shot("khatmah"); text(t("khatmah.readMore")).tap()
        waitFor("reader opens at page 22", 20_000) { saved().reading.lastRead?.let { l -> app.content.meta.first { it.surah == l.surah && it.ayah == l.ayah }.page } in 21..22 }
        back(); back(); step("khatmah plan, portion, reader")
        scrollTo(By.text(t("ramadan.title"))).tap(); shot("ramadan")
        scrollTo(By.text(t("ramadan.iftar"))); shot("ramadan-table"); back(); step("Ramadan timetable")
        scrollTo(By.text(t("wird.title"))).tap(); text(t("wird.istighfar")).tap()
        waitFor("wird saved") { "istighfar" in saved().wird.done }
        text("2/10"); shot("wird"); back(); step("wird")
        // ---- Day 21 of Ramadan: the Hijri calendar is moved, the clock stays real ----
        val next = com.zakaria.noor.core.Hijri.currentOrNextRamadan(today, 0)
        instrumentation.runOnMainSync { s.settings = s.settings.copy(hijriOffset = Duration.between(today.atStartOfDay(), next.start.atStartOfDay()).toDays().toInt() + 20) }
        val r = com.zakaria.noor.core.Hijri.currentOrNextRamadan(today, s.settings.hijriOffset); val dayOf = r.dayOf(today)!!
        tab("tab.prayer"); find(By.text(t("ramadan.dayOf").format(dayOf, r.days))).tap()
        waitFor("a suhoor or iftar countdown") { device.hasObject(By.text(t("ramadan.iftarIn"))) || device.hasObject(By.text(t("ramadan.suhoorEndsIn"))) }
        val owed = s.worship.fasts
        scrollTo(By.desc("${t("ramadan.day")} 3")).tap(); desc("${t("ramadan.day")} 3: ${t("fast.fasted")}").tap()
        waitFor("a missed fast is owed") { saved().worship.fasts == owed + 1 }
        shot("ramadan-day"); back(); step("fasting log, day $dayOf")
        instrumentation.runOnMainSync { s.settings = s.settings.copy(hijriOffset = 0) }

        // ---- Arabic, dark ----
        tab("tab.prayer"); desc(t("settings.title")).tap()
        text(t("settings.language")); shot("settings")
        instrumentation.runOnMainSync { s.settings = s.settings.copy(language = "ar", theme = "dark") }
        text("الإعدادات"); back(); text(t("home.nextPrayer")); shot("arabic")
        tab("tab.quran"); shot("arabic-quran"); tab("tab.ibadah"); shot("arabic-ibadah"); tab("tab.prayer"); step("Arabic right to left")

        step("SCREENS PASSED")
    }

    /** Not a check: takes the store pictures (android/store) in the three languages. */
    @Test fun storePictures() {
        watchFront()
        val today = LocalDate.now()
        for (lang in listOf("en", "fr", "ar")) {
            instrumentation.runOnMainSync {
                s.settings = Settings(language = lang, theme = "light"); s.place = Place(33.5731, -7.5898, if (lang == "ar") "الدار البيضاء" else "Casablanca", "MA"); s.usage = Usage(celebrated = today.toString()); s.reading = Reading()
                var w = Worship(); for (d in 0L..6L) for (p in Prayer.five.take(if (d == 0L) 1 else 5)) w = w.with(today.minusDays(d).toString(), p.key, "onTime"); s.worship = w
            }
            launch(); text(t("home.nextPrayer")); shot("store-$lang-1")
            tab("tab.quran"); text(app.content.surahs[0].title(lang)).tap(); text("1:1"); shot("store-$lang-2"); back()
            tab("tab.adkar"); shot("store-$lang-3"); tab("tab.qibla"); shot("store-$lang-4"); tab("tab.ibadah"); shot("store-$lang-5"); tab("tab.prayer")
        }
        step("PICTURES TAKEN")
    }

    /** What the iOS app has beyond the main screens: felicitation, gliding, picture cards, map, countdown, widgets. */
    @OptIn(androidx.glance.ExperimentalGlanceApi::class)
    @Test fun extras() {
        watchFront()
        instrumentation.runOnMainSync {
            s.settings = Settings(language = "en", theme = "light", scrollSpeed = 4); s.place = Place(33.5731, -7.5898, "Casablanca", "MA"); s.tasbih = Tasbih(count = 7); s.worship = Worship()
            s.usage = Usage(days = (1..4).map { LocalDate.now().minusDays(it * 3L).toString() }.toSet(), first = LocalDate.now().minusDays(12).toString()); s.reading = Reading(adkarDone = 128)
        }
        launch(); text("128"); shot("celebration"); text(t("adkar.celebrateDismiss")).tap()
        waitFor("celebration closed") { !device.hasObject(By.text("128")) }
        scrollTo(By.text(t("rate.title"))); shot("rate"); desc(t("rate.dismiss")).tap()
        waitFor("rating card retired") { saved().usage.rateDone && !device.hasObject(By.text(t("rate.title"))) }
        val hm = java.time.format.DateTimeFormatter.ofPattern("HH:mm"); val exact = PrayerService.times(s.config!!, LocalDate.now())!!
        for (p in Prayer.entries) text(exact.getValue(p).atZone(java.time.ZoneId.systemDefault()).format(hm))
        step("celebration once, rating card once")

        if (!Alarms.exactAllowed(app)) {
            instrumentation.runOnMainSync { s.settings = s.settings.copy(notifications = true) }
            scrollTop(By.text(com.zakaria.noor.ui.exactAlarmText("en"))); shot("exact")
            instrumentation.runOnMainSync { s.settings = s.settings.copy(notifications = false) }; step("Home warns that the adhan may be late")
        }
        tab("tab.quran"); text("Al-Baqarah").tap(); text("2:1"); desc(t("quran.autoScroll")).tap()
        waitFor("the page glides by itself", 25_000) { (saved().reading.lastRead?.ayah ?: 1) >= 3 }
        text("5/5"); shot("glide"); desc(t("quran.stopScroll")).tap(); SystemClock.sleep(700)
        val stop = saved().reading.lastRead; SystemClock.sleep(1500); assertEquals("stays where it stopped", stop, saved().reading.lastRead); step("auto-scroll glides and stops")

        find(By.desc(t("share.title"))).tap(); text(t("share.action")); SystemClock.sleep(900); shot("share")
        File(app.cacheDir, "share").deleteRecursively()
        clickNode(text(t("share.action")).let { o -> generateSequence(o) { it.parent }.first { it.isClickable } })
        val png = File(app.cacheDir, "share/noor.png")
        waitFor("the picture is written") { android.graphics.BitmapFactory.decodeFile(png.path)?.let { it.width == 1080 && it.height == 1350 } == true }
        SystemClock.sleep(1500); png.copyTo(File(app.filesDir, "shot%02d-card.png".format(++shots)), true); shot("chooser"); step("picture card 1080 x 1350")
        launch(); text(t("home.nextPrayer"))

        tab("tab.qibla"); scrollTo(By.text(t("qibla.showMap"))).tap(); text(t("qibla.mapHint")); waitFor("streets on the map", 30_000) { colours() > 40 }; SystemClock.sleep(1500); shot("map")
        text(t("qibla.mapRoute")).tap(); SystemClock.sleep(4000); shot("map-route"); back(); step("map")

        allowNotifications()
        val manager = app.getSystemService(NotificationManager::class.java); manager.cancelAll()
        instrumentation.runOnMainSync { s.settings = s.settings.copy(countdown = true); com.zakaria.noor.notify.Ticker.refresh(app) }
        waitFor("countdown notification") { manager.activeNotifications.any { it.notification.extras.getBoolean("android.chronometerCountDown") && it.isOngoing } }
        instrumentation.runOnMainSync { s.settings = s.settings.copy(countdown = false); com.zakaria.noor.notify.Ticker.refresh(app) }
        waitFor("countdown gone") { manager.activeNotifications.isEmpty() }; step("countdown notification")

        val sizes = listOf(Triple("prayer-s", com.zakaria.noor.widget.PrayerWidget(), 160 to 160), Triple("prayer-m", com.zakaria.noor.widget.PrayerWidget(), 340 to 160), Triple("prayer-l", com.zakaria.noor.widget.PrayerWidget(), 340 to 340),
            Triple("ramadan", com.zakaria.noor.widget.RamadanWidget(), 250 to 110), Triple("tasbih", com.zakaria.noor.widget.TasbihWidget(), 160 to 170), Triple("verse", com.zakaria.noor.widget.VerseWidget(), 340 to 170))
        for (lang in listOf("en", "ar")) {
            instrumentation.runOnMainSync { s.settings = s.settings.copy(language = lang) }
            for ((name, widget, wh) in sizes) {
                val views = kotlinx.coroutines.runBlocking { widget.composeAt(wh.first, wh.second) }
                instrumentation.runOnMainSync {
                    val d = app.resources.displayMetrics.density; val w = (wh.first * d).toInt(); val h = (wh.second * d).toInt()
                    val host = android.widget.FrameLayout(front ?: app); host.addView(views.apply(app, host), w, h)
                    host.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY)); host.layout(0, 0, w, h)
                    val seen = mutableListOf<String>(); fun walk(v: android.view.View) { if (v is android.widget.TextView) seen += v.text.toString(); if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i)) }; walk(host)
                    if (name.startsWith("prayer")) assertTrue("$name shows the next prayer: $seen", t("prayer.${PrayerService.next(s.config!!, Instant.now())!!.first.key}") in seen)
                    if (name == "tasbih") assertTrue("$name shows the count: $seen", "7" in seen || "0" in seen)
                    val b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888); host.draw(android.graphics.Canvas(b))
                    File(app.filesDir, "shot%02d-w-$lang-$name.png".format(++shots)).outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                }
            }
        }
        step("EXTRAS PASSED")
    }
    @OptIn(androidx.glance.ExperimentalGlanceApi::class)
    private suspend fun androidx.glance.appwidget.GlanceAppWidget.composeAt(w: Int, h: Int): android.widget.RemoteViews = compose(app, size = androidx.compose.ui.unit.DpSize(w.dp, h.dp))

    /** Measures frame times while opening and scrolling; compare the logged numbers between two versions on the same device. */
    @Test fun smooth() {
        watchFront()
        instrumentation.runOnMainSync { s.settings = Settings(language = "en", theme = "light"); s.place = Place(33.5731, -7.5898, "Casablanca", "MA"); s.usage = Usage(celebrated = LocalDate.now().toString()); s.reading = Reading() }
        launch(); text(t("home.nextPrayer")); SystemClock.sleep(1500)
        val thread = android.os.HandlerThread("frames").apply { start() }; val times = java.util.Collections.synchronizedList(mutableListOf<Double>())
        val listener = android.view.Window.OnFrameMetricsAvailableListener { _, m, _ -> times += m.getMetric(android.view.FrameMetrics.TOTAL_DURATION) / 1e6 }
        instrumentation.runOnMainSync { front!!.window.addOnFrameMetricsAvailableListener(listener, android.os.Handler(thread.looper)) }
        fun measure(name: String, body: () -> Unit) {
            times.clear(); body(); val l = times.toList().sorted()
            if (l.isEmpty()) step("SMOOTH $name: no frames") else step("SMOOTH %-14s %4d frames, median %.1f ms, 95%% %.1f ms, worst %.0f ms, slow (>25 ms) %d".format(java.util.Locale.ENGLISH, name, l.size, l[l.size / 2], l[(l.size * 95 / 100).coerceAtMost(l.lastIndex)], l.last(), l.count { it > 25 }))
        }
        val w = device.displayWidth / 2; val h = device.displayHeight
        fun scroll(n: Int) = repeat(n) { drag(Point(w, h * 7 / 10), Point(w, h * 3 / 10), 14) }
        measure("home at rest") { SystemClock.sleep(5000) }
        SystemClock.sleep(3000)
        for (round in 1..3) for (key in listOf("tab.qibla", "tab.quran", "tab.adkar", "tab.ibadah", "tab.prayer")) measure("$round $key") { tab(key); SystemClock.sleep(300) }
        measure("open adkar") { tab("tab.adkar"); SystemClock.sleep(800) }
        measure("scroll adkar") { scroll(5) }
        measure("open quran") { tab("tab.quran"); SystemClock.sleep(800) }
        measure("scroll surahs") { scroll(6) }
        instrumentation.runOnMainSync { s.reading = s.reading.copy(bookmarks = (1..30).map { com.zakaria.noor.data.Bookmark(3, it) }) }
        tab("tab.prayer"); tab("tab.quran"); repeat(3) { drag(Point(w, h * 3 / 10), Point(w, h * 8 / 10), 5) }; scrollTop(By.text("Al-Baqarah")); measure("open surah") { text("Al-Baqarah").tap(); SystemClock.sleep(1200) }
        measure("scroll surah") { scroll(12) }
        back(); step("SMOOTH DONE")
    }

    /** Needs the internet to be off. */
    @Test fun offline() {
        watchFront(); assertFalse("turn the internet off first", online())
        instrumentation.runOnMainSync { s.settings = Settings(language = "en", theme = "light"); s.place = Place(33.5731, -7.5898, "Casablanca", "MA"); s.usage = Usage(celebrated = LocalDate.now().toString()) }
        launch(); tab("tab.qibla"); scrollTo(By.text(t("qibla.showMap"))).tap(); find(By.text(t("net.offline")), 30_000); text(t("common.retry")); shot("map-offline"); step("map says there is no internet"); back()
        tab("tab.quran"); text("Al-Fatihah").tap(); desc("Play").tap(); SystemClock.sleep(700); shot("play-offline"); find(By.desc("Play"), 1_000); step("recitation gives up cleanly"); back()
        if (Build.HARDWARE == "ranchu") {                                   // on the emulator the test may switch the internet back on
            tab("tab.qibla"); scrollTo(By.text(t("qibla.showMap"))).tap(); find(By.text(t("net.offline")), 30_000)
            device.executeShellCommand("svc wifi enable"); device.executeShellCommand("svc data enable")
            waitFor("the map comes by itself", 40_000) { colours() > 40 && !device.hasObject(By.text(t("net.offline"))) }; shot("map-back"); step("map loads when the internet returns")
        }
        step("OFFLINE PASSED")
    }

    /** What only a real phone shows. Its owner taps Allow for the location. Needs the internet. */
    @Test fun realPhone() {
        watchFront(); assertTrue("turn the internet on first", online())
        instrumentation.runOnMainSync { s.settings = Settings(language = "en", theme = "light"); s.place = null; s.usage = Usage(celebrated = LocalDate.now().toString()) }
        launch()
        if (!Locator.allowed(app)) { text(t("common.continue")).tap(); step("TAP ALLOW: location") }
        waitFor("position and town", 120_000) { !s.place?.name.isNullOrEmpty() }
        step("town ${s.place!!.name}, method ${s.settings.method}"); text(t("home.nextPrayer")); shot("real-home")

        tab("tab.quran"); text("Al-Fatihah").tap(); desc("Play").tap(); find(By.desc("Pause"), 40_000)
        val audio = app.getSystemService(android.media.AudioManager::class.java)
        waitFor("sound is playing") { audio.isMusicActive }; SystemClock.sleep(4000); assertTrue("still playing", audio.isMusicActive); shot("play")
        desc("Pause").tap(); waitFor("paused") { !audio.isMusicActive }; step("recitation plays and pauses"); back()

        val sensors = app.getSystemService(android.hardware.SensorManager::class.java); var events = 0; var accuracy = -9
        val listener = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(e: android.hardware.SensorEvent) { events++ }
            override fun onAccuracyChanged(x: android.hardware.Sensor?, a: Int) { accuracy = a }
        }
        sensors.registerListener(listener, sensors.getDefaultSensor(android.hardware.Sensor.TYPE_ROTATION_VECTOR), android.hardware.SensorManager.SENSOR_DELAY_UI)
        SystemClock.sleep(3000); sensors.unregisterListener(listener)
        tab("tab.qibla"); shot("real-qibla"); step("compass: $events readings in 3 s, accuracy $accuracy of 3"); assertTrue("compass readings", events > 10)
        step("REAL PHONE PASSED")
    }

    /** A real alarm while the app is in the background. Allowing exact alarms is a user choice; run it with and without. */
    @Test fun adhanRings() {
        watchFront()
        instrumentation.runOnMainSync { s.settings = Settings(language = "ar"); s.place = Place(33.5731, -7.5898, "Casablanca", "MA") }
        instrumentation.runOnMainSync { s.usage = Usage(celebrated = LocalDate.now().toString()); s.worship = Worship() }
        launch(); text(t("home.nextPrayer"))
        val times = PrayerService.times(s.config!!, LocalDate.now())!!
        // ---- A real adhan alarm, with the app closed ----
        allowNotifications()
        val manager = app.getSystemService(NotificationManager::class.java); manager.cancelAll()
        val at = Instant.now().plusSeconds(70)
        val shift = Duration.between(times.getValue(Prayer.Dhuhr), at).toMinutes().toInt()
        instrumentation.runOnMainSync {
            s.worship = Worship()
            s.settings = s.settings.copy(notifications = true, adkarReminders = false, enabledPrayers = setOf("dhuhr"), offsets = List(6) { if (it == Prayer.Dhuhr.ordinal) shift else 0 })
            Alarms.reschedule(app)
        }
        val due = Alarms.next(app)!!
        step("alarm set for ${due.at}, exact=${Alarms.exactAllowed(app)}")
        assertTrue("due within 2 minutes: ${due.at}", Duration.between(Instant.now(), due.at).seconds in 1..130)
        device.executeShellCommand("input keyevent KEYCODE_HOME")
        waitFor("the adhan notification", 200_000) { manager.activeNotifications.isNotEmpty() }
        val late = Duration.between(due.at, Instant.now()).seconds
        val n = manager.activeNotifications.first().notification
        step("notification ${n.extras.getString("android.title")} came $late s after its time")
        assertEquals("adhan", n.channelId)
        n.actions.first().actionIntent.send()
        waitFor("Prayed saved from the notification") { saved().worship.log.values.any { it["dhuhr"] == "onTime" } }

        val before = saved().let { listOf(it.settings, it.worship, it.reading, it.tasbih, it.place) }
        launch(); text(t("home.nextPrayer"))
        assertEquals("nothing lost", before.take(4), saved().let { listOf(it.settings, it.worship, it.reading, it.tasbih) })
        step("ALARM PASSED")
    }

    private fun clickNode(o: UiObject2) {
        val center = o.visibleCenter
        val root = instrumentation.uiAutomation.rootInActiveWindow
        fun walk(n: android.view.accessibility.AccessibilityNodeInfo?): Boolean {
            n ?: return false
            for (i in 0 until n.childCount) if (walk(n.getChild(i))) return true
            val r = android.graphics.Rect().also(n::getBoundsInScreen)
            return n.isClickable && r.contains(center.x, center.y) && n.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
        }
        assertTrue("menu item clicked", walk(root))
    }
}
