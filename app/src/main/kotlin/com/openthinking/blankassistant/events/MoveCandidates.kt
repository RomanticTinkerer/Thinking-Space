package com.openthinking.blankassistant.events

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Events
import com.openthinking.blankassistant.reminder.Reminders
import com.openthinking.blankassistant.storage.CaptureStore
import com.openthinking.blankassistant.storage.MemoryMeta
import timber.log.Timber
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Memories with a reminder still ahead, as things a "moved to 4:30" message could be about. Call off the main thread. */
object MoveCandidates {
    fun load(context: Context): List<Candidate> {
        val meta = MemoryMeta(context)
        val now = System.currentTimeMillis()
        return meta.reminders().filterValues { it > now }.map { (base, at) ->
            val text = (meta.caption(base) + "\n" + meta.ocr(base).orEmpty()).trim().take(300)
            Candidate(base, text, Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDateTime())
        }
    }

    /**
     * Moves the older memory's reminder to [at], and shifts the calendar events it added by the same amount.
     * False when the memory's image is gone. Call off the main thread.
     */
    fun move(context: Context, m: Move, at: Long): Boolean {
        val base = m.candidate.id
        val image = CaptureStore.existingImages(context)["$base.png"]?.first ?: return false
        Reminders.schedule(context, image, base, at)
        moveEvents(context, base, at - m.candidate.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
        return true
    }

    // Never asks for calendar access here: without it the events just stay where they are.
    private fun moveEvents(context: Context, base: String, by: Long) {
        val meta = MemoryMeta(context)
        val ids = meta.eventIds(base)
        if (ids.isEmpty()) return
        val perms = listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        if (perms.any { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }) return
        val resolver = context.contentResolver
        for (id in ids) {
            runCatching {
                val uri = ContentUris.withAppendedId(Events.CONTENT_URI, id)
                val span = resolver.query(uri, arrayOf(Events.DTSTART, Events.DTEND, Events.ALL_DAY), "${Events.DELETED}=0", null, null)
                    ?.use { c -> if (c.moveToFirst()) Triple(c.getLong(0), c.getLong(1), c.getInt(2) != 0) else null }
                if (span == null) {
                    meta.unlinkEvent(base, id) // deleted in the calendar app
                    return@runCatching
                }
                val (start, end, allDay) = span
                if (allDay) return@runCatching // an all-day event has no time to move to
                val values = ContentValues().apply {
                    put(Events.DTSTART, start + by)
                    put(Events.DTEND, end + by)
                }
                resolver.update(uri, values, null, null)
            }.onFailure { Timber.w(it, "Could not move calendar event %d", id) }
        }
    }
}

/** First few words of the older memory, for the chip. */
fun Move.title(): String = candidate.text.split(Regex("\\s+")).filter { it.isNotBlank() }.take(3).joinToString(" ").take(24)

/** "4:30 PM", or "Sun 6:00 PM" when the day changes too. */
fun Move.whenText(): String {
    val time = newAt.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    return if (newAt.toLocalDate() == candidate.at.toLocalDate()) time else newAt.format(DateTimeFormatter.ofPattern("EEE ")) + time
}
