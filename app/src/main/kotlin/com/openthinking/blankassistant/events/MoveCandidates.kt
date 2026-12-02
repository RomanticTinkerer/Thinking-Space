package com.openthinking.blankassistant.events

import android.content.Context
import com.openthinking.blankassistant.storage.MemoryMeta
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
}

/** First few words of the older memory, for the chip. */
fun Move.title(): String = candidate.text.split(Regex("\\s+")).filter { it.isNotBlank() }.take(3).joinToString(" ").take(24)

/** "4:30 PM", or "Sun 6:00 PM" when the day changes too. */
fun Move.whenText(): String {
    val time = newAt.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    return if (newAt.toLocalDate() == candidate.at.toLocalDate()) time else newAt.format(DateTimeFormatter.ofPattern("EEE ")) + time
}
