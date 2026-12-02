package com.openthinking.blankassistant.text

import com.openthinking.blankassistant.events.CalendarEvent
import com.openthinking.blankassistant.events.EventParser
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Rule-based intent detection for voice note transcripts: extracts a reminder (with a time)
 * or a to-do (no time) using [EventParser] and [Todos], returning null on plain chatter.
 */
object Intents {
    enum class Kind { REMINDER, TODO }

    data class Found(val kind: Kind, val title: String, val at: Long? = null)

    private val I = RegexOption.IGNORE_CASE
    private val WS = Regex("""\s+""")
    private val REMIND_PREFIX = Regex("""^(?:remind\s+me|reminder|to-?\s?do|task)\b\s*[:\-\u2013]?\s*""", I)
    private val LEAD_PREP = Regex("""^(?:at|on|in|for|by|about|that|to)\b\s*""", I)
    private val TRAIL_PREP = Regex("""\s*\b(?:at|on|in|for|by|to)$""", I)
    private val EXPLICIT_TODAY = Regex("""\b(?:today|tonight)\b""", I)
    private val MIDNIGHT_WORD = Regex("""\bmidnight\b""", I)
    private val PAST_CHATTER = Regex(
        """^(?:(?:i|we|they|he|she)\s+(?:just\s+)?(?:had|was|were|went|did|called|met|saw|bought|got|made|sent|paid|finished|missed)|yesterday)\b""",
        I,
    )
    private val EXPLICIT_INTENT = Regex("""^(?:remind\s+me|reminder\b|to-?\s?do\b)""", I)
    private val FIRST_PERSON_MODAL = Regex("""^i\s+(?=(?:need|have)\s+to\b)""", I)

    fun find(
        transcript: String,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Found? {
        val text = transcript.trim().replace(WS, " ")
        if (text.isBlank() || text.endsWith("?")) return null
        if (!EXPLICIT_INTENT.containsMatchIn(text) && PAST_CHATTER.containsMatchIn(text)) return null

        // 1. Transcript names a date, weekday, or duration (with or without a time).
        EventParser.parse(text, now, zone, dayFirst = true).firstOrNull()?.let { e ->
            val at = eventTime(e, now, zone, bareTime = false)
            if (at != null) return Found(Kind.REMINDER, cleanTitle(e.title), at)
        }

        // 2. Time with no date (e.g. "remind me to call mom at 6"): supply today on line 0 so line 1 keeps the action words.
        EventParser.parse("reminder today\n$text", now, zone, dayFirst = true).firstOrNull { !it.allDay }?.let { e ->
            val at = eventTime(e, now, zone, bareTime = !EXPLICIT_TODAY.containsMatchIn(text))
            if (at != null) return Found(Kind.REMINDER, cleanTitle(e.title), at)
        }

        // 3. To-do phrase (with an optional due date, or no time at all).
        val stripped = cleanTitle(text, fallback = "")
        val candidates = listOfNotNull(
            text,
            text.replace(FIRST_PERSON_MODAL, ""),
            stripped.takeIf { it.isNotBlank() },
        ).distinct()
        val todo = Todos.split(candidates, "").direct.firstOrNull()
            ?: if (EXPLICIT_INTENT.containsMatchIn(text) && stripped.isNotBlank()) stripped else null
        if (todo == null) return null

        val due = Todos.due(todo, now, zone)
        if (due != null) {
            val at = normalizeDue(todo, due, now, zone)
            val title = EventParser.parse("due\n$todo", now, zone, dayFirst = true).firstOrNull()?.title ?: todo
            if (at != null) return Found(Kind.REMINDER, cleanTitle(title), at)
        }
        return Found(Kind.TODO, todo, null)
    }

    private fun eventTime(e: CalendarEvent, now: Long, zone: ZoneId, bareTime: Boolean): Long? {
        if (e.allDay) {
            val day = Instant.ofEpochMilli(e.start).atZone(ZoneOffset.UTC).toLocalDate()
            val at = day.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
            return if (at > now) at else null
        }
        var at = e.start
        if (bareTime && at <= now) {
            at = Instant.ofEpochMilli(at).atZone(zone).plusDays(1).toInstant().toEpochMilli()
        }
        return if (at > now) at else null
    }

    private fun normalizeDue(todo: String, due: Long, now: Long, zone: ZoneId): Long? {
        val local = Instant.ofEpochMilli(due).atZone(zone)
        val at = if (local.toLocalTime() == LocalTime.MIDNIGHT && !MIDNIGHT_WORD.containsMatchIn(todo)) {
            local.toLocalDate().atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        } else {
            due
        }
        return if (at > now) at else null
    }

    private fun cleanTitle(raw: String, fallback: String = "Reminder"): String {
        var s = raw.trim().replace(WS, " ")
        s = s.replace(REMIND_PREFIX, "")
        // EventParser can leave prepositions around removed dates/times ("remind me at  to call mom").
        while (true) {
            val next = s.replace(LEAD_PREP, "").replace(TRAIL_PREP, "").trim()
            if (next == s) break
            s = next
        }
        s = s.trimEnd('.', ',', ';', '!', ' ')
        if (s.isBlank()) return fallback
        return s.replaceFirstChar { it.uppercase() }
    }
}
