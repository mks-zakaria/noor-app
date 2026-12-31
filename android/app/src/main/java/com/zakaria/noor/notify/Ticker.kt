package com.zakaria.noor.notify

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.zakaria.noor.MainActivity
import com.zakaria.noor.NoorApp
import com.zakaria.noor.R
import com.zakaria.noor.core.Fasting
import com.zakaria.noor.core.PrayerService
import com.zakaria.noor.ui.clockText
import com.zakaria.noor.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant

/** Redraws what shows the next prayer outside the app (widgets, countdown notification) at every prayer and at midnight. */
object Ticker {
    private const val COUNTDOWN = "countdown"
    private const val ID = 7

    fun refresh(context: Context, done: () -> Unit = {}) {
        val app = context.applicationContext as NoorApp
        countdown(app); schedule(app)
        CoroutineScope(Dispatchers.Default).launch { try { Widgets.updateAll(app) } finally { done() } }
    }

    private fun schedule(app: NoorApp) {
        val manager = app.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(app, 3, Intent(app, TickReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val widgets = Widgets.receivers.any { AppWidgetManager.getInstance(app).getAppWidgetIds(ComponentName(app, it.java)).isNotEmpty() }
        val c = app.state.config
        if (c == null || (!widgets && !app.state.settings.countdown)) { manager.cancel(pending); return }
        val now = Instant.now()
        val midnight = now.atZone(c.zone).toLocalDate().plusDays(1).atStartOfDay(c.zone).toInstant()
        val at = minOf(PrayerService.next(c, now)?.second ?: midnight, midnight).plusSeconds(1).toEpochMilli()
        if (Alarms.exactAllowed(app)) manager.setExact(AlarmManager.RTC, at, pending) else manager.set(AlarmManager.RTC, at, pending)
    }

    private fun countdown(app: NoorApp) {
        val manager = app.getSystemService(NotificationManager::class.java); val s = app.state; val c = s.config; val now = Instant.now()
        val next = c?.let { PrayerService.next(it, now) }
        if (!s.settings.countdown || c == null || next == null || !Alarms.canNotify(app)) { manager.cancel(ID); return }
        fun t(k: String) = app.content.t(k, s.lang)
        val fast = Fasting.next(now, c, s.settings.hijriOffset)
        val at = fast?.at ?: next.second
        val title = if (fast != null) t(if (fast.iftar) "ramadan.iftar" else "ramadan.suhoorEnds") else t("prayer.${next.first.key}")
        manager.createNotificationChannel(NotificationChannel(COUNTDOWN, t("settings.liveActivity"), NotificationManager.IMPORTANCE_LOW).apply { lockscreenVisibility = Notification.VISIBILITY_PUBLIC })
        manager.notify(ID, NotificationCompat.Builder(app, COUNTDOWN).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("$title  ${clockText(at, s.settings.hour12)}").setContentText(s.place?.name.orEmpty())
            .setWhen(at.toEpochMilli()).setUsesChronometer(true).setChronometerCountDown(true)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setColor(0xFF0E7A5F.toInt())
            .setContentIntent(PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build())
    }
}

class TickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { val p = goAsync(); Ticker.refresh(context) { p.finish() } }
}
