package com.openthinking.blankassistant.reminder

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.util.Size
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Date
import java.util.Locale
import timber.log.Timber
import com.openthinking.blankassistant.R
import com.openthinking.blankassistant.ViewerActivity
import com.openthinking.blankassistant.isVault
import com.openthinking.blankassistant.storage.AppSettings
import com.openthinking.blankassistant.storage.CaptureStore
import com.openthinking.blankassistant.storage.MemoryMeta
import com.openthinking.blankassistant.text.Titles
import com.openthinking.blankassistant.widget.TodayWidget

/**
 * "Remind me about this screenshot": one alarm per screenshot, set like a clock alarm (exact, shown in the
 * status bar, fires in Doze), that posts an actionable notification. A repeating one books its next time as it fires.
 */
object Reminders {
    private const val CHANNEL_ID = "alarms" // "reminders" was a quiet channel; sound can't be changed on an existing one
    private const val SUGGEST_TAG = "suggest"
    private const val SUGGEST_CHANNEL_ID = "suggestions" // a question, not an alarm: no alarm sound
    private const val EXTRA_BASE = "base"
    private const val EXTRA_AT = "at"
    private const val EXTRA_TITLE = "title"
    const val ACTION_DONE = "com.openthinking.blankassistant.reminder.ACTION_DONE"
    const val ACTION_SNOOZE = "com.openthinking.blankassistant.reminder.ACTION_SNOOZE"
    private const val ACTION_SNOOZED = "com.openthinking.blankassistant.reminder.ACTION_SNOOZED"
    const val ACTION_ACCEPT_SUGGESTION = "com.openthinking.blankassistant.reminder.ACTION_ACCEPT_SUGGESTION"
    const val ACTION_DISMISS_SUGGESTION = "com.openthinking.blankassistant.reminder.ACTION_DISMISS_SUGGESTION"

    fun hoursFromNow(h: Int) = System.currentTimeMillis() + h * DateUtils.HOUR_IN_MILLIS

    /** Next time the clock hits [hour]:[minute], at least [daysAhead] days out (today's slot is skipped once it has passed). */
    fun nextAt(hour: Int, daysAhead: Int = 0, minute: Int = 0): Long {
        val c = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, daysAhead)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= System.currentTimeMillis()) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    /**
     * Moves a time the app picked by itself (snooze, an event's default alarm) out of quiet hours.
     * Never use it on a time the user chose. Keeps [at] if the shift would land at or after [before].
     */
    fun quiet(context: Context, at: Long, before: Long = Long.MAX_VALUE): Long {
        if (!AppSettings.quiet(context)) return at
        val shifted = Quiet.shift(at, AppSettings.quietStart(context), AppSettings.quietEnd(context), ZoneId.systemDefault())
        return if (shifted < before) shifted else at
    }

    fun schedule(context: Context, image: Uri, base: String, at: Long) {
        setAlarm(context, image, base, at, alarmIntent(context, image, base))
        MemoryMeta(context).setReminderAt(base, at)
        TodayWidget.refresh(context)
    }

    private fun setAlarm(context: Context, image: Uri, base: String, at: Long, pi: PendingIntent) {
        val am = context.getSystemService(AlarmManager::class.java)
        if (am == null) {
            Timber.e("AlarmManager unavailable; cannot schedule reminder for $base")
            return
        }
        val show = PendingIntent.getActivity(
            context,
            base.hashCode(),
            Intent(context, ViewerActivity::class.java).setData(image),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                try {
                    am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pi)
                } catch (e: SecurityException) {
                    Timber.w(e, "Exact alarm permission missing; falling back to setAndAllowWhileIdle")
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                }
            }
        } catch (t: Throwable) {
            Timber.e(t, "Failed to schedule reminder for $base at $at")
        }
    }

    fun cancel(context: Context, image: Uri, base: String) {
        context.getSystemService(AlarmManager::class.java)?.cancel(alarmIntent(context, image, base))
        cancelSnoozed(context, image, base)
        context.getSystemService(NotificationManager::class.java)?.cancel(SUGGEST_TAG, base.hashCode())
        val meta = MemoryMeta(context)
        meta.setReminderAt(base, 0L)
        meta.setRepeat(base, null, 0L) // so a later one-time reminder here doesn't inherit the old rule
        TodayWidget.refresh(context)
    }

    @Synchronized
    fun rearm(context: Context) {
        val meta = MemoryMeta(context)
        val pending = meta.reminders()
        if (pending.isEmpty()) return

        // Vaulted memories are not in MediaStore, but their reminders still count.
        val shots = (CaptureStore.listShots(context) + CaptureStore.vaultShots(context)).associateBy { it.baseName }
        val now = System.currentTimeMillis()

        for (base in pending.keys) {
            // Read again: listShots() is slow and the user may have cancelled or moved this reminder meanwhile.
            val at = meta.reminderAt(base)
            if (at <= 0L) continue
            val shot = shots[base]
            if (shot == null) {
                meta.setReminderAt(base, 0L)
                continue
            }
            if (at <= now) {
                fire(context, shot.uri, base) // once, even if several repeats were missed
            } else {
                schedule(context, shot.uri, base, at)
            }
        }
    }

    /** The reminder's own time came: show it, then book the next one if it repeats. */
    @Synchronized
    private fun fire(context: Context, image: Uri, base: String) {
        val meta = MemoryMeta(context)
        val at = meta.reminderAt(base)
        if (at <= 0L) return // nothing booked: a late or duplicate alarm after Done or cancel
        val rule = meta.repeat(base)
        val now = System.currentTimeMillis()
        // rearm() and a late alarm can both arrive for one time. The first moved the series on, so skip the second.
        // A minute of slack, so an alarm that lands a bit early (clock change, inexact fallback) still counts.
        if (rule != null && at > now + DateUtils.MINUTE_IN_MILLIS) return
        notify(context, image, base)
        // Count from the series' first time (or the booked one), never from now, so a late alarm does not shift it
        // and a monthly 31st comes back to the 31st after February. Past [at] too, so an early alarm books the next one.
        if (rule != null) {
            meta.setHandled(base, 0L) // this repeat is new, so not done yet
            val from = meta.repeatFrom(base)?.takeIf { it > 0L } ?: at
            schedule(context, image, base, Repeat.next(from, rule, ZoneId.systemDefault(), maxOf(now, at)))
        } else {
            meta.setReminderAt(base, 0L)
        }
    }

    // A repeating reminder's snooze gets its own alarm, so the next repeat stays booked.
    // ponytail: that one-off snooze is not saved, so a reboot drops it (the series survives); save its time if that matters.
    private fun snoozedIntent(context: Context, image: Uri, base: String) = alarmIntent(context, image, base, ACTION_SNOOZED)

    private fun cancelSnoozed(context: Context, image: Uri, base: String) {
        context.getSystemService(AlarmManager::class.java)?.cancel(snoozedIntent(context, image, base))
    }

    // Same data Uri + class + action => same PendingIntent, so cancel() finds what schedule() set.
    private fun alarmIntent(context: Context, image: Uri, base: String, action: String? = null): PendingIntent = PendingIntent.getBroadcast(
        context,
        base.hashCode(),
        Intent(context, ReminderReceiver::class.java).setAction(action).setData(image).putExtra(EXTRA_BASE, base),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun ensureChannel(context: Context, nm: NotificationManager) {
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.notif_channel_reminders), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
                )
                enableVibration(true)
            },
        )
    }

    /** Asks the user before setting a reminder detected from a voice note transcript. */
    internal fun askSet(context: Context, image: Uri, base: String, title: String, at: Long) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(SUGGEST_CHANNEL_ID, context.getString(R.string.notif_channel_suggestions), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context,
            base.hashCode() * 31 + 3,
            Intent(context, ViewerActivity::class.java).setData(image),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val setIntent = PendingIntent.getBroadcast(
            context,
            base.hashCode() * 31 + 4,
            Intent(context, ReminderReceiver::class.java)
                .setAction(ACTION_ACCEPT_SUGGESTION)
                .setData(image)
                .putExtra(EXTRA_BASE, base)
                .putExtra(EXTRA_AT, at)
                .putExtra(EXTRA_TITLE, title),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val noIntent = PendingIntent.getBroadcast(
            context,
            base.hashCode() * 31 + 5,
            Intent(context, ReminderReceiver::class.java)
                .setAction(ACTION_DISMISS_SUGGESTION)
                .setData(image)
                .putExtra(EXTRA_BASE, base),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val setAction = Notification.Action.Builder(null, context.getString(R.string.action_set_reminder), setIntent).build()
        val noAction = Notification.Action.Builder(null, context.getString(R.string.action_no), noIntent).build()
        val publicVersion = Notification.Builder(context, SUGGEST_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(context.getString(R.string.notif_suggest_title))
            .setContentText(context.getString(R.string.notif_reminder_public))
            .build()
        val body = "$title, ${formatSuggestTime(context, at)}"
        val notification = Notification.Builder(context, SUGGEST_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(context.getString(R.string.notif_suggest_title))
            .setContentText(body)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .addAction(setAction)
            .addAction(noAction)
            .build()
        runCatching { nm.notify(SUGGEST_TAG, base.hashCode(), notification) }
    }

    private fun formatSuggestTime(context: Context, at: Long): String {
        val time = DateFormat.getTimeFormat(context).format(Date(at))
        if (DateUtils.isToday(at)) return time
        val zone = ZoneId.systemDefault()
        val date = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
        val day = if (date == LocalDate.now(zone).plusDays(1)) {
            "tomorrow"
        } else {
            date.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()))
        }
        return "$day $time"
    }

    internal fun notify(context: Context, image: Uri, base: String) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(context, nm)
        val open = PendingIntent.getActivity(
            context,
            base.hashCode(),
            Intent(context, ViewerActivity::class.java).setData(image),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val doneIntent = PendingIntent.getBroadcast(
            context,
            base.hashCode() * 31 + 1,
            Intent(context, ReminderReceiver::class.java)
                .setAction(ACTION_DONE)
                .setData(image)
                .putExtra(EXTRA_BASE, base),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val snoozeIntent = PendingIntent.getBroadcast(
            context,
            base.hashCode() * 31 + 2,
            Intent(context, ReminderReceiver::class.java)
                .setAction(ACTION_SNOOZE)
                .setData(image)
                .putExtra(EXTRA_BASE, base),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val doneAction = Notification.Action.Builder(
            null,
            context.getString(R.string.action_done),
            doneIntent,
        ).build()
        val snoozeAction = Notification.Action.Builder(
            null,
            context.getString(R.string.action_snooze_1h),
            snoozeIntent,
        ).build()

        // A vaulted memory shows nothing of itself: no picture, no caption. The base check also covers an alarm
        // booked before the memory moved, whose Uri still points at the old public file.
        val vaulted = image.isVault(context) || base in CaptureStore.vaultFiles(context)
        val meta = MemoryMeta(context)
        val caption = if (vaulted) "" else meta.caption(base).trim()
        val title = (if (vaulted) null else Titles.of(caption, meta.ocr(base))) ?: context.getString(R.string.notif_reminder)
        // The full caption when the title had to cut it, otherwise the plain line.
        val text = caption.takeIf { it.isNotEmpty() && it != title } ?: context.getString(R.string.notif_reminder_body)

        val thumbnail = if (vaulted) null else runCatching {
            context.contentResolver.loadThumbnail(image, Size(512, 512), null)
        }.getOrNull()

        val publicVersion = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(context.getString(R.string.notif_reminder))
            .setContentText(context.getString(R.string.notif_reminder_public))
            .build()

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .addAction(doneAction)
            .addAction(snoozeAction)

        if (thumbnail != null) {
            builder.setStyle(Notification.BigPictureStyle().bigPicture(thumbnail))
        }

        nm.notify(base.hashCode(), builder.build())
    }

    class ReminderReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val image = intent.data ?: return
            val base = intent.getStringExtra(EXTRA_BASE) ?: return
            // Off the main thread: fire() can wait on rearm(), which does slow MediaStore work under the same lock.
            val pending = goAsync()
            Thread {
                try {
                    handle(context, intent, image, base)
                    TodayWidget.refresh(context) // fired, done or snoozed
                } finally {
                    pending.finish()
                }
            }.start()
        }

        private fun handle(context: Context, intent: Intent, image: Uri, base: String) {
            when (intent.action) {
                ACTION_DONE -> {
                    val meta = MemoryMeta(context)
                    meta.setHandled(base, System.currentTimeMillis())
                    // Done on a repeating reminder keeps the next one booked.
                    if (meta.repeat(base) == null) cancel(context, image, base) else cancelSnoozed(context, image, base)
                    context.getSystemService(NotificationManager::class.java)?.cancel(base.hashCode())
                }
                ACTION_SNOOZE -> {
                    val at = quiet(context, hoursFromNow(1))
                    if (MemoryMeta(context).repeat(base) == null) {
                        schedule(context, image, base, at)
                    } else {
                        setAlarm(context, image, base, at, snoozedIntent(context, image, base))
                    }
                    context.getSystemService(NotificationManager::class.java)?.cancel(base.hashCode())
                }
                ACTION_SNOOZED -> notify(context, image, base)
                TodoNotices.ACTION_ADD, TodoNotices.ACTION_HIDE -> TodoNotices.answer(context, intent, base)
                ACTION_ACCEPT_SUGGESTION -> {
                    val at = intent.getLongExtra(EXTRA_AT, 0L)
                    val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
                    if (at > 0L) {
                        val targetUri = CaptureStore.vaultFiles(context)[base]?.firstOrNull()?.let {
                            CaptureStore.vaultShotUri(context, it)
                        } ?: image
                        schedule(context, targetUri, base, at)
                        if (title.isNotBlank()) {
                            val meta = MemoryMeta(context)
                            if (meta.caption(base).isBlank()) meta.setCaption(base, title)
                        }
                    }
                    context.getSystemService(NotificationManager::class.java)?.cancel(SUGGEST_TAG, base.hashCode())
                }
                ACTION_DISMISS_SUGGESTION -> {
                    context.getSystemService(NotificationManager::class.java)?.cancel(SUGGEST_TAG, base.hashCode())
                }
                else -> fire(context, image, base)
            }
        }
    }

    class BootReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val pending = goAsync()
            Thread {
                try {
                    Digest.arm(context)
                    rearm(context)
                    TodayWidget.refresh(context) // also covers a clock or time zone change
                } finally {
                    pending.finish()
                }
            }.start()
        }
    }
}
