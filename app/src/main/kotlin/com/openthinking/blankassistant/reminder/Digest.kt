package com.openthinking.blankassistant.reminder

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import timber.log.Timber
import com.openthinking.blankassistant.GalleryActivity
import com.openthinking.blankassistant.R
import com.openthinking.blankassistant.storage.AppSettings
import com.openthinking.blankassistant.storage.CaptureStore
import com.openthinking.blankassistant.storage.MemoryMeta
import com.openthinking.blankassistant.text.Titles
import com.openthinking.blankassistant.text.Todos
import com.openthinking.blankassistant.today.Agendas
import com.openthinking.blankassistant.today.Entry
import com.openthinking.blankassistant.today.Kind

/** One quiet notification each morning that lists what is due today. Off unless switched on in settings. */
object Digest {
    private const val CHANNEL_ID = "digest"
    private const val NOTIFICATION_ID = 0x0D16E57

    /** Books the next summary, or cancels it when the setting is off. Call after boot, a clock change or a settings change. */
    fun arm(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = alarmIntent(context)
        if (!AppSettings.digest(context)) {
            am.cancel(pi)
            return
        }
        val minute = AppSettings.digestMinute(context)
        // A minute ahead, so an alarm that lands a moment early does not book itself again for the same morning.
        val now = ZonedDateTime.now().plusMinutes(1)
        var next = now.toLocalDate().atTime(minute / 60, minute % 60).atZone(now.zone)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val at = next.toInstant().toEpochMilli()
        // No setAlarmClock here: a summary should not put an alarm icon in the status bar.
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            Timber.w(e, "Exact alarm permission missing; morning summary falls back to an inexact alarm")
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun alarmIntent(context: Context) = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, DigestReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /**
     * Same rules as the gallery's Today strip: open reminders and due to-dos, cut to what is overdue or due before midnight.
     * Overdue first. Only memories in [shots] count, so vaulted ones (left out of listShots) never show.
     */
    internal fun today(context: Context, shots: List<CaptureStore.Shot> = CaptureStore.listShots(context)): List<Entry> {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val rows = MemoryMeta(context).all()
        val live = shots.map { it.baseName }.toSet() // skip leftovers of deleted screenshots
        val fallback = context.getString(R.string.today_fallback_title)
        val reminders = ArrayList<Entry>()
        val todos = ArrayList<Entry>()
        val handled = HashSet<String>()
        val fromImages = AppSettings.todoSuggestions(context)
        for ((base, m) in rows) {
            if (base !in live) continue
            val caption = m.caption.orEmpty()
            val split = Todos.split(listOf(caption, m.transcript.orEmpty()), if (fromImages) m.ocr.orEmpty() else "")
            val items = Todos.shown(split, m.kept, m.dismissed).first
            if (m.remindAt > 0) {
                val title = Titles.of(caption, m.ocr) ?: items.firstOrNull() ?: fallback
                reminders += Entry(base, title, m.remindAt, Kind.REMINDER)
                if (m.handledAt >= m.remindAt) handled += base
            }
            for (item in items) {
                if (item in m.done) continue
                Todos.due(item, now, zone)?.let { todos += Entry(base, item, it, Kind.TODO) }
            }
        }
        val agenda = Agendas.build(reminders, todos, handled, now, zone, max = Int.MAX_VALUE)
        val midnight = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return agenda.overdue + agenda.next.filter { it.at < midnight }
    }

    private fun post(context: Context, entries: List<Entry>) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.notif_channel_digest), NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, GalleryActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = context.resources.getQuantityString(R.plurals.digest_title, entries.size, entries.size)
        val lines = entries.take(5).joinToString("\n") { it.title.lineSequence().first().trim() }
        val publicVersion = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(title)
            .build()
        nm.notify(
            NOTIFICATION_ID,
            Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_alarm)
                .setContentTitle(title)
                .setContentText(entries.take(3).joinToString(", ") { it.title.lineSequence().first().trim() })
                .setStyle(Notification.BigTextStyle().bigText(lines))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
                .build(),
        )
    }

    class DigestReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // Off the main thread: listing screenshots and parsing to-do dates is slow.
            val pending = goAsync()
            Thread {
                try {
                    if (AppSettings.digest(context)) {
                        val entries = runCatching { today(context) }.onFailure { Timber.e(it, "Morning summary failed") }.getOrDefault(emptyList())
                        if (entries.isNotEmpty()) post(context, entries)
                    }
                } finally {
                    arm(context) // tomorrow's, even if today's failed
                    pending.finish()
                }
            }.start()
        }
    }
}
