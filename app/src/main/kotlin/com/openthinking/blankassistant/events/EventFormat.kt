package com.openthinking.blankassistant.events

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** One way to be reminded about an event: what to show, and when the alarm goes off. */
data class ReminderOption(val label: String, val at: Long, val preferred: Boolean = false)

private val DEADLINE_WORDS = Regex("""\b(due|deadline|submit\w*|closes?|apply\s+by|last\s+date)\b""", RegexOption.IGNORE_CASE)
private val RENEWAL_WORDS = Regex("""\b(renew\w*|expires?|expiry|valid\s+until|warranty)\b""", RegexOption.IGNORE_CASE)
private val ZONE_LABELS = mapOf(
    "Asia/Kolkata" to ("IST" to "IST"),
    "America/New_York" to ("EST" to "EDT"),
    "America/Los_Angeles" to ("PST" to "PDT"),
    "America/Chicago" to ("CST" to "CDT"),
    "America/Denver" to ("MST" to "MDT"),
    "Europe/Paris" to ("CET" to "CEST"),
    "Europe/London" to ("GMT" to "BST"),
)

private fun shortZoneLabel(t: ZonedDateTime, locale: Locale): String {
    if (t.zone.id == "GMT") return "GMT"
    if (t.zone.normalized() == ZoneOffset.UTC) return "UTC"
    ZONE_LABELS[t.zone.id]?.let { (std, dst) ->
        return if (t.zone.rules.isDaylightSavings(t.toInstant())) dst else std
    }
    return DateTimeFormatter.ofPattern("z", locale).format(t)
}

/** "Fri, 21 Nov · 6:30 PM", "Fri, 21 Nov · 3:00 PM EST (1:30 AM IST)", or "Fri, 21 Nov · All day". All-day events are UTC midnights, so they are read in UTC. */
fun CalendarEvent.whenText(zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String {
    val day = DateTimeFormatter.ofPattern("EEE, d MMM", locale)
    if (allDay) return Instant.ofEpochMilli(start).atZone(ZoneOffset.UTC).format(day) + " \u00b7 All day"
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
    val local = Instant.ofEpochMilli(start).atZone(zone)
    val src = sourceZone?.let { Instant.ofEpochMilli(start).atZone(it) }
    if (src != null && src.offset != local.offset) {
        val srcLabel = sourceZoneLabel ?: shortZoneLabel(src, locale)
        return "${src.format(day)} \u00b7 ${src.format(time)} $srcLabel (${local.format(time)} ${shortZoneLabel(local, locale)})"
    }
    return local.format(day) + " \u00b7 " + local.format(time)
}

/** Alarm times that are still ahead of [now]. All-day events ring at 9 AM, since they have no time of their own. */
fun CalendarEvent.reminderOptions(
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): List<ReminderOption> {
    val hour = 3_600_000L
    val text = "$title $notes"
    val isRenewal = RENEWAL_WORDS.containsMatchIn(text)
    val isDeadline = !isRenewal && DEADLINE_WORDS.containsMatchIn(text)

    val all = if (allDay) {
        val nine = Instant.ofEpochMilli(start).atZone(ZoneOffset.UTC).toLocalDate().atTime(9, 0)
        fun at(days: Long) = nine.minusDays(days).atZone(zone).toInstant().toEpochMilli()
        val list = mutableListOf(
            ReminderOption("9 AM that day", at(0), preferred = !isRenewal && !isDeadline),
            ReminderOption("9 AM the day before", at(1), preferred = !isRenewal && isDeadline),
        )
        if (isRenewal) {
            list += ReminderOption("30 days before", at(30), preferred = true)
        }
        list
    } else {
        val list = mutableListOf(
            ReminderOption("At event time", start),
            ReminderOption("15 minutes before", start - hour / 4),
            ReminderOption("1 hour before", start - hour, preferred = !isRenewal && !isDeadline),
            ReminderOption("1 day before", start - 24 * hour, preferred = !isRenewal && isDeadline),
        )
        if (isRenewal) {
            val thirtyDays = Instant.ofEpochMilli(start).atZone(zone).toLocalDate().minusDays(30).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
            list += ReminderOption("30 days before", thirtyDays, preferred = true)
        }
        list
    }
    return all.filter { it.at > now }
}

/** The alarm a one-tap "Remind me" sets. */
fun List<ReminderOption>.default(): ReminderOption? = firstOrNull { it.preferred } ?: firstOrNull()
