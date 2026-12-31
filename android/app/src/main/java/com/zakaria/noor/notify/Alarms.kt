package com.zakaria.noor.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.zakaria.noor.MainActivity
import com.zakaria.noor.NoorApp
import com.zakaria.noor.R
import com.zakaria.noor.core.Hijri
import com.zakaria.noor.core.Khatmah
import com.zakaria.noor.core.Prayer
import com.zakaria.noor.core.PrayerConfig
import com.zakaria.noor.core.PrayerService
import com.zakaria.noor.data.Settings
import com.zakaria.noor.data.with
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** One alert to show at [at]. [adhan] ones carry the prayer and its day for the "Prayed ✓" button. */
data class Alert(val id: String, val at: Instant, val title: String, val body: String, val prayer: Prayer? = null, val day: LocalDate? = null)

/** Decides which alerts are due. Pure: no Android, so it is unit-tested. */
object AlertPlanner {
    fun plan(s: Settings, c: PrayerConfig, lang: String, now: Instant, days: Int = 3, khatmah: Khatmah = Khatmah(), t: (String) -> String): List<Alert> {
        if (!s.notifications) return emptyList()
        val out = mutableListOf<Alert>()
        val today = now.atZone(c.zone).toLocalDate()
        val clock = DateTimeFormatter.ofPattern(if (s.hour12) "h:mm a" else "HH:mm")
        for (i in 0 until days) {
            val day = today.plusDays(i.toLong())
            val times = PrayerService.times(c, day) ?: continue
            val ramadanDay = Hijri.currentOrNextRamadan(day, s.hijriOffset).dayOf(day)
            for (p in Prayer.five) {
                if (p.key !in s.enabledPrayers) continue
                val name = t("prayer.${p.key}")
                out += if (p == Prayer.Maghrib && ramadanDay != null && s.iftarAlert)
                    Alert("${p.key}.$day", times.getValue(p), t("notif.iftarTitle"), t("notif.iftarBody"), p, day)
                else Alert("${p.key}.$day", times.getValue(p), if (lang == "ar") name else "$name — ${p.ar}",
                    "${t("notif.body")} $name. حَيَّ عَلَى الصَّلَاة", p, day)
            }
            if (s.adkarReminders) {
                out += Alert("adkar.am.$day", day.atTime(LocalTime.of(7, 0)).atZone(c.zone).toInstant(), t("notif.adkarTitle"), t("notif.adkarMorning"))
                out += Alert("adkar.pm.$day", day.atTime(LocalTime.of(19, 0)).atZone(c.zone).toInstant(), t("notif.adkarTitle"), t("notif.adkarEvening"))
            }
            val at = khatmah.reminder
            if (at != null && khatmah.plan != null && !khatmah.finished && khatmah.daysUntilStart(day) == 0 && !(i == 0 && khatmah.todayDone(day)))
                out += Alert("khatmah.$day", day.atTime(at / 60, at % 60).atZone(c.zone).toInstant(), t("notif.khatmahTitle"), t("notif.khatmahBody"))
            if (ramadanDay != null && s.suhoorReminder) {
                val fajr = times.getValue(Prayer.Fajr)
                out += Alert("suhoor.$day", fajr.minusSeconds(s.suhoorLead * 60L), t("notif.suhoorTitle"),
                    t("notif.suhoorBody").replace("%@", "%s").format(s.suhoorLead, fajr.atZone(c.zone).format(clock)))
            }
            // The odd nights of the last ten begin at Maghrib of days 20, 22, 24, 26 and 28.
            if (s.qadrReminders && ramadanDay in listOf(20, 22, 24, 26, 28))
                out += Alert("qadr.$day", times.getValue(Prayer.Isha).plusSeconds(1800), t("notif.qadrTitle"), t("notif.qadrBody").format(ramadanDay!! + 1))
        }
        return out.filter { it.at > now }.sortedBy { it.at }
    }
}

/** Sets one alarm for the next alert; when it rings, the next one is set. Survives restarts through [BootReceiver]. */
object Alarms {
    private const val ADHAN = "adhan"
    private const val REMINDERS = "reminders"

    private fun plan(app: NoorApp, now: Instant): List<Alert> {
        val c = app.state.config ?: return emptyList()
        return AlertPlanner.plan(app.state.settings, c, app.state.lang, now, khatmah = app.state.khatmah) { app.content.t(it, app.state.lang) }
    }

    fun next(context: Context, now: Instant = Instant.now()): Alert? = plan(context.applicationContext as NoorApp, now).firstOrNull()

    fun reschedule(context: Context, now: Instant = Instant.now()) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val alert = next(context, now)
        val intent = Intent(context, AlarmReceiver::class.java)
        if (alert != null) intent.putExtra("at", alert.at.toEpochMilli())
        val pending = PendingIntent.getBroadcast(context, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (alert == null) { manager.cancel(pending); return }
        val at = alert.at.toEpochMilli()
        if (exactAllowed(context)) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
    }

    /** From Android 12 the user can refuse exact alarms; alerts then may come a few minutes late. */
    fun exactAllowed(context: Context) =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** Shows every alert that became due in the last 15 minutes up to [now]; older ones are pointless. */
    fun ring(context: Context, dueSince: Instant, now: Instant = Instant.now()) {
        val from = maxOf(dueSince.minusSeconds(1), now.minusSeconds(900))
        plan(context.applicationContext as NoorApp, from).filter { it.at <= now }.forEach { show(context, it) }
    }

    fun canNotify(context: Context) =
        Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(context: Context, a: Alert) {
        if (!canNotify(context)) return
        val app = context.applicationContext as NoorApp
        val manager = context.getSystemService(NotificationManager::class.java)
        channels(app, manager)
        val adhan = a.prayer != null && app.state.settings.adhanSound
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(context, if (adhan) ADHAN else REMINDERS)
            .setSmallIcon(R.drawable.ic_notification).setContentTitle(a.title).setContentText(a.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(a.body)).setContentIntent(open).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (a.prayer != null) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
        if (a.prayer != null && a.day != null) {
            val prayed = Intent(context, PrayedReceiver::class.java).setData(Uri.parse("noor:${a.id}"))
                .putExtra("prayer", a.prayer.key).putExtra("day", a.day.toString()).putExtra("id", a.id.hashCode())
            b.addAction(0, app.content.t("notif.prayedAction", app.state.lang),
                PendingIntent.getBroadcast(context, 2, prayed, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        }
        manager.notify(a.id.hashCode(), b.build())
    }

    private fun channels(app: NoorApp, manager: NotificationManager) {
        val lang = app.state.lang
        manager.createNotificationChannel(NotificationChannel(ADHAN, app.content.t("settings.notifications", lang), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(Uri.parse("android.resource://${app.packageName}/${R.raw.adhan_notif}"),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        })
        manager.createNotificationChannel(NotificationChannel(REMINDERS, app.content.t("settings.adkarReminders", lang), NotificationManager.IMPORTANCE_DEFAULT))
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val at = intent.getLongExtra("at", 0)
        if (at > 0) Alarms.ring(context, Instant.ofEpochMilli(at))
        Alarms.reschedule(context)
    }
}

/** After a restart, an app update, or a clock or time-zone change, the alarm must be set again. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { Alarms.reschedule(context); val p = goAsync(); Ticker.refresh(context) { p.finish() } }
}

/** The "Prayed ✓" button of a prayer alert. */
class PrayedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val state = (context.applicationContext as NoorApp).state
        state.worship = state.worship.with(intent.getStringExtra("day") ?: return, intent.getStringExtra("prayer") ?: return, "onTime")
        context.getSystemService(NotificationManager::class.java).cancel(intent.getIntExtra("id", 0))
    }
}
