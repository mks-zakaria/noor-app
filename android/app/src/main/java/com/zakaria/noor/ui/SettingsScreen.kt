package com.zakaria.noor.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as Android
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zakaria.noor.core.Method
import com.zakaria.noor.core.Prayer
import com.zakaria.noor.data.Settings
import com.zakaria.noor.notify.Alarms
import com.zakaria.noor.notify.Alert
import com.zakaria.noor.notify.Ticker
import com.zakaria.noor.widget.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant

@Composable
fun Choices(title: String, options: List<Pair<String, String>>, selected: String, close: () -> Unit, pick: (String) -> Unit) = AlertDialog(
    close, { TextButton(close) { Text(t("common.done")) } }, title = { Text(title) }, containerColor = C.card,
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            for ((id, label) in options) Row(Modifier.fillMaxWidth().clickable { pick(id); close() }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(id == selected, null, Modifier.padding(8.dp)); Text(label, color = C.text)
            }
        }
    })

@Composable
private fun Toggle(label: String, on: Boolean, set: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clickable { set(!on) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp), color = C.text); Switch(on, null)
    }

@Composable
private fun Pick(label: String, options: List<Pair<String, String>>, selected: String, pick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { open = true }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp), color = C.text)
        Text(options.firstOrNull { it.first == selected }?.second ?: "", Modifier.weight(1f, false), color = C.primary)
    }
    if (open) Choices(label, options, selected, { open = false }, pick)
}

@Composable
private fun Steps(label: String, value: Int, range: IntRange, set: (Int) -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(label, Modifier.weight(1f), color = C.text)
    IconButton({ set((value - 1).coerceIn(range)) }) { Icon(Icons.Default.Remove, "$label −") }
    Text(if (value > 0) "+$value" else "$value", color = C.primary)
    IconButton({ set((value + 1).coerceIn(range)) }) { Icon(Icons.Default.Add, "$label +") }
}

fun exactAlarmText(lang: String) = when (lang) { "ar" -> "اسمح بالمنبّهات الدقيقة ليصل الأذان في وقته"; "fr" -> "Autorisez les alarmes exactes pour que l'adhan arrive à l'heure"; else -> "Allow exact alarms so the adhan arrives on time" }
/** Android's own "Alarms & reminders" page for this app. */
fun openExactAlarms(context: android.content.Context) { if (Build.VERSION.SDK_INT >= 31) context.startActivity(Intent(Android.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))) }

@Composable
fun SettingsScreen() {
    val app = LocalApp.current; val st = state; val s = st.settings; val context = LocalContext.current; val scope = rememberCoroutineScope(); val c = content
    fun set(v: Settings) { st.settings = v; st.place?.let { st.applyCountry(it.country) }; Alarms.reschedule(app); Ticker.refresh(app) }
    var askExact by remember { mutableStateOf(false) }
    var afterAsk by remember { mutableStateOf<(Boolean) -> Unit>({}) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> afterAsk(ok) }
    var exact by remember { mutableStateOf(Alarms.exactAllowed(context)) }
    LaunchedEffect(Unit) { while (true) { delay(1500); exact = Alarms.exactAllowed(context) } }

    fun openExact() = openExactAlarms(context)
    val exactText = exactAlarmText(st.lang)
    // Android 14 and later refuse exact alarms until the user allows them; the adhan would come late.
    if (askExact) AlertDialog({ askExact = false }, { TextButton({ askExact = false; openExact() }) { Text(t("common.continue")) } }, containerColor = C.card,
        dismissButton = { TextButton({ askExact = false }) { Text(t("rate.dismiss")) } }, text = { Text(exactText) })

    fun notify(on: Boolean, apply: (Boolean) -> Unit) {
        if (on && !Alarms.canNotify(context) && Build.VERSION.SDK_INT >= 33) { afterAsk = apply; ask.launch(Manifest.permission.POST_NOTIFICATIONS) } else apply(on)
    }
    Page(t("settings.title")) {
        item { Section { Pick(t("settings.language"), listOf("system" to t("lang.system"), "ar" to "العربية", "fr" to "Français", "en" to "English"), s.language) { set(s.copy(language = it)) } } }
        item {
            val place = st.place
            if (place == null) LocationCard() else Section(t("settings.location")) { Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) { Text(t("settings.currentLocation"), Modifier.weight(1f), color = C.text); Text(place.name.ifEmpty { "%.2f, %.2f".format(place.lat, place.lng) }, color = C.secondary) } }
        }
        item {
            Section(t("settings.calculation"), t("settings.methodAutoFooter")) {
                Toggle(t("settings.methodAuto"), s.methodAuto) { set(s.copy(methodAuto = it)) }
                Pick(t("settings.method"), Method.entries.map { it.key to it.label }, s.method) { set(s.copy(method = it, methodAuto = false)) }
                Pick(t("settings.madhab"), listOf("o" to t("madhab.other"), "h" to t("madhab.hanafi")), if (s.hanafi) "h" else "o") { set(s.copy(hanafi = it == "h", methodAuto = false)) }
                Steps(t("settings.hijriAdjust"), s.hijriOffset, -2..2) { set(s.copy(hijriOffset = it)) }
            }
        }
        item {
            Section(t("settings.adjustTimes"), t("settings.adjustFooter")) {
                Prayer.entries.forEachIndexed { i, p -> Steps(t("prayer.${p.key}"), s.offsets[i], -30..30) { v -> set(s.copy(offsets = s.offsets.toMutableList().also { it[i] = v })) } }
                if (s.offsets.any { it != 0 }) TextButton({ set(s.copy(offsets = List(6) { 0 })) }) { Text(t("settings.adjustReset")) }
            }
        }
        item {
            Section(t("settings.display")) {
                Pick(t("settings.theme"), listOf("system", "light", "dark").map { it to t("theme.$it") }, s.theme) { set(s.copy(theme = it)) }
                Toggle(t("settings.hour12"), s.hour12) { set(s.copy(hour12 = it)) }
            }
        }
        item {
            Section(t("settings.widget"), t("settings.widget.footer")) {
                for ((name, receiver) in listOf("widget.prayerName" to PrayerWidgetReceiver::class.java, "widget.ramadanName" to RamadanWidgetReceiver::class.java, "widget.tasbihName" to TasbihWidgetReceiver::class.java, "widget.verseName" to VerseWidgetReceiver::class.java))
                    Row(Modifier.fillMaxWidth().clickable { Widgets.pin(context, receiver) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { Text(t(name), Modifier.weight(1f), color = C.text); Icon(Icons.Default.Add, null, tint = C.primary) }
                Pick(t("settings.widget.display"), listOf("arabic", "english", "both").map { it to t("widget.display.$it") }, s.verseDisplay) { set(s.copy(verseDisplay = it)) }
            }
        }
        item { Section(footer = t("settings.notificationsFooter")) {
            Toggle(t("settings.notifications"), s.notifications) { on -> notify(on) { set(st.settings.copy(notifications = it)); askExact = it && !Alarms.exactAllowed(context) } }
            if (s.notifications && st.place == null) Small(t("settings.notifyNeedsLocation"), color = C.accent)
            if (s.notifications && !exact) TextButton(::openExact) { Text(exactText, color = C.accent) }
        } }
        if (s.notifications) {
            item { Section(t("settings.notifyFor")) { for (p in Prayer.five) Toggle(t("prayer.${p.key}"), p.key in s.enabledPrayers) { set(s.copy(enabledPrayers = if (it) s.enabledPrayers + p.key else s.enabledPrayers - p.key)) } } }
            item { Section(footer = t("settings.adhanFooter")) {
                Toggle(t("settings.adhanSound"), s.adhanSound) { set(s.copy(adhanSound = it)) }
                TextButton({ scope.launch { delay(5000); Alarms.show(app, Alert("test", Instant.now(), c.t("notif.testTitle", st.lang), c.t("notif.testBody", st.lang), Prayer.Fajr)) } }) { Text(t("settings.testAdhan")) }
            } }
            item { Section(footer = t("settings.adkarRemindersFooter")) { Toggle(t("settings.adkarReminders"), s.adkarReminders) { set(s.copy(adkarReminders = it)) } } }
            item { Section(t("settings.ramadanAlerts"), t("settings.ramadanAlertsFooter")) {
                Toggle(t("settings.suhoorReminder"), s.suhoorReminder) { set(s.copy(suhoorReminder = it)) }
                if (s.suhoorReminder) Pick(t("settings.suhoorLead"), listOf(15, 30, 45, 60).map { "$it" to t("settings.minutesBefore", it) }, "${s.suhoorLead}") { set(s.copy(suhoorLead = it.toInt())) }
                Toggle(t("settings.iftarAlert"), s.iftarAlert) { set(s.copy(iftarAlert = it)) }
                Toggle(t("settings.qadrReminders"), s.qadrReminders) { set(s.copy(qadrReminders = it)) }
            } }
        }
        item { Section(t("ramadan.title"), t("settings.imsakFooter")) { Pick(t("settings.imsak"), listOf(0, 5, 10, 15, 20).map { "$it" to if (it == 0) t("settings.imsakNone") else t("settings.minutesBefore", it) }, "${s.imsak}") { set(s.copy(imsak = it.toInt())) } } }
        item { Section(footer = t("settings.liveActivityFooter")) { Toggle(t("settings.liveActivity"), s.countdown) { on -> notify(on) { set(st.settings.copy(countdown = it)) } } } }
        item { Section(footer = t("settings.rateFooter")) {
            val message = "${t("settings.shareAppMessage")}\nhttps://${Store.LINK}"; val shareTitle = t("settings.shareApp")
            Row(Modifier.fillMaxWidth().clickable { Store.open(context) }.heightIn(min = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Icon(Icons.Default.Star, null, tint = C.accent); Text(t("settings.rate"), color = C.text) }
            Row(Modifier.fillMaxWidth().clickable { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message), shareTitle)) }.heightIn(min = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Icon(Icons.Default.Share, null, tint = C.primary); Text(shareTitle, color = C.text) }
        } }
        item { Section(t("settings.about")) {
            for ((k, v) in listOf("settings.reciter" to "Mishary Rashid Alafasy", "settings.version" to (context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "")))
                Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) { Text(t(k), Modifier.weight(1f), color = C.text); Text(v, color = C.secondary) }
        } }
    }
}
